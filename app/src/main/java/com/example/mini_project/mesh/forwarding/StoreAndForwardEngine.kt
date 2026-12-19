package com.example.mini_project.mesh.forwarding

import android.util.Log
import com.example.mini_project.data.repository.MessageRepository
import com.example.mini_project.domain.model.Message
import com.example.mini_project.domain.model.MessageStatus
import com.example.mini_project.mesh.routing.BfsRouter
import com.example.mini_project.mesh.topology.TopologyGraph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

class StoreAndForwardEngine(
    val localNodeId: String,
    val graph: TopologyGraph,
    val messageRepository: MessageRepository,
    val messageForwarder: MessageForwarder,
    val scope: CoroutineScope = CoroutineScope(Dispatchers.Default),
    private val clock: () -> Long = System::currentTimeMillis
) {
    companion object {
        private const val TAG = "StoreAndForwardEngine"
        const val CHECK_INTERVAL_MS = 5_000L
        // SENDING/FORWARDED means radio accepted but no E2E ACK yet. Give the
        // ACK time to travel before resending to avoid duplicate storms.
        const val ACK_WAIT_TIMEOUT_MS = 20_000L
        // Connection/discovery callbacks can arrive in bursts. Coalesce them so
        // only one retry pass runs at a time.
        const val IMMEDIATE_CHECK_THROTTLE_MS = 1_000L
    }

    private var retryJob: Job? = null
    private val processing = AtomicBoolean(false)
    private val lastAttemptAt = ConcurrentHashMap<String, Long>()

    @Volatile
    private var lastImmediateCheckAt = 0L

    fun start() {
        retryJob?.cancel()
        retryJob = scope.launch {
            while (isActive) {
                delay(CHECK_INTERVAL_MS)
                processPendingRetries()
            }
        }
        Log.d(TAG, "[STORE_FWD] Store-and-Forward retry engine started")
    }

    fun stop() {
        retryJob?.cancel()
        Log.d(TAG, "[STORE_FWD] Store-and-Forward retry engine stopped")
    }

    /**
     * Ask for an immediate retry pass after a peer connection/open or route
     * recovery. Throttled so a burst of GATT callbacks cannot stampede the
     * same queued messages.
     */
    fun triggerImmediateCheck() {
        val now = clock()
        if (now - lastImmediateCheckAt < IMMEDIATE_CHECK_THROTTLE_MS) return
        lastImmediateCheckAt = now
        scope.launch { processPendingRetries() }
    }

    fun processPendingRetries() {
        // The periodic loop, peer-discovery callback, connection callback and
        // topology gossip all call this. Without single-flight the same message
        // could be loaded by two passes and transmitted twice.
        if (!processing.compareAndSet(false, true)) {
            Log.d(TAG, "[STORE_FWD] Retry pass already running, skipping duplicate pass")
            return
        }
        try {
            processPendingRetriesLocked()
        } finally {
            processing.set(false)
        }
    }

    private fun processPendingRetriesLocked() {
        val now = clock()
        messageForwarder.flushRelayQueue(now)

        val pendingMessages = messageRepository.getPendingRetryMessages(maxRetries = Message.MAX_RETRIES)
        if (pendingMessages.isEmpty()) {
            lastAttemptAt.clear()
            return
        }

        Log.d(TAG, "[STORE_FWD] Evaluating ${pendingMessages.size} queued/retrying messages")
        val pendingIds = pendingMessages.mapTo(HashSet()) { it.messageId }
        lastAttemptAt.keys.retainAll(pendingIds)

        for (queued in pendingMessages) {
            // Image content is chunked and has its own transfer pipeline; this
            // engine only retries single-packet messages.
            if (queued.isImage) continue

            // Re-read: an E2E ACK or a user action may have changed this row
            // after the query above.
            val message = try {
                messageRepository.getMessage(queued.messageId)
            } catch (e: Exception) {
                queued
            } ?: continue

            if (message.status.isTerminal) {
                lastAttemptAt.remove(message.messageId)
                continue
            }

            if (message.isGroupText) {
                // Group traffic has no BFS destination and no final ACK. Keep
                // its bounded fan-out retries separate from unicast ACK timing.
                val last = lastAttemptAt[message.messageId]
                if ((last == null || now - last >= CHECK_INTERVAL_MS) &&
                    messageForwarder.retryGroupText(message)
                ) {
                    lastAttemptAt[message.messageId] = now
                }
                continue
            }

            // SENDING/FORWARDED: wait for E2E ACK before resending. Measure
            // from the last actual attempt, not from createdAt, otherwise every
            // pass after the first 30 seconds resends again. Initial sends come
            // from the UI, not this engine, so the first time a SENDING message
            // is observed here becomes its ACK window start.
            val inFlight = message.status == MessageStatus.SENDING ||
                message.status == MessageStatus.FORWARDED
            if (inFlight) {
                val lastAttempt = lastAttemptAt[message.messageId]
                if (lastAttempt == null) {
                    lastAttemptAt[message.messageId] = now
                    Log.d(TAG, "[STORE_FWD] ${message.messageId} first observed in ${message.status}; starting ${ACK_WAIT_TIMEOUT_MS}ms ACK window")
                    continue
                }
                val ageMs = now - lastAttempt
                if (ageMs < ACK_WAIT_TIMEOUT_MS) {
                    Log.d(TAG, "[STORE_FWD] ${message.messageId} awaiting E2E ACK (${ageMs}ms < ${ACK_WAIT_TIMEOUT_MS}ms), skipping")
                    continue
                }
            }

            // Exhaustion is checked only after the final in-flight attempt has
            // had its full ACK window; otherwise retry #5 would be marked
            // FAILED a few seconds after sending, before a slow ACK could land.
            if (message.retryCount >= Message.MAX_RETRIES) {
                Log.w(TAG, "[STORE_FWD] Message ${message.messageId} reached max retries (${Message.MAX_RETRIES}). Marking FAILED.")
                // Use the forwarder so the UI is notified and the SQL terminal
                // guard applies (a late DELIVERED ACK may have arrived meanwhile).
                messageForwarder.updateStatus(message.messageId, MessageStatus.FAILED)
                lastAttemptAt.remove(message.messageId)
                continue
            }

            if (inFlight) {
                Log.d(TAG, "[STORE_FWD] ${message.messageId} no E2E ACK after ${now - (lastAttemptAt[message.messageId] ?: now)}ms, resending (attempt ${message.retryCount + 1})")
            }

            // Check if route exists to destination (or direct peer reachable)
            val directPeer = try { messageForwarder.peerManager.getPeer(message.destinationId) } catch (e: Exception) { null }
            val directReachable = directPeer?.bluetoothAddress != null
            val route = BfsRouter.findShortestRoute(graph, localNodeId, message.destinationId)
            if (route != null || directReachable) {
                Log.d(TAG, "[STORE_FWD] Path available for ${message.destinationId} (direct=$directReachable, route=$route). Retrying transmission (Attempt ${message.retryCount + 1})...")
                messageRepository.updateMessageStatus(message.messageId, MessageStatus.RETRYING, retryIncrement = true)
                // Notify the UI so the status icon updates immediately.
                // We can't use messageForwarder.updateStatus() here because it
                // doesn't support retryIncrement; instead invoke the callback
                // directly after the DB write above.
                messageForwarder.onMessageStatusUpdated?.invoke(message.messageId, MessageStatus.RETRYING)
                lastAttemptAt[message.messageId] = now

                messageForwarder.sendOutgoingMessage(message) { newStatus ->
                    Log.d(TAG, "[STORE_FWD] Retry result for ${message.messageId}: $newStatus")
                }
            } else {
                Log.d(TAG, "[STORE_FWD] Still no route to ${message.destinationId}. Keeping QUEUED.")
            }
        }
    }
}
