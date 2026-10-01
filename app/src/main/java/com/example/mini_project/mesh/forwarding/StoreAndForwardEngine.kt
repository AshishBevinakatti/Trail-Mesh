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

class StoreAndForwardEngine(
    val localNodeId: String,
    val graph: TopologyGraph,
    val messageRepository: MessageRepository,
    val messageForwarder: MessageForwarder,
    val scope: CoroutineScope = CoroutineScope(Dispatchers.Default)
) {
    companion object {
        private const val TAG = "StoreAndForwardEngine"
        const val CHECK_INTERVAL_MS = 15_000L // 15 seconds
    }

    private var retryJob: Job? = null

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

    fun processPendingRetries() {
        val pendingMessages = messageRepository.getPendingRetryMessages(maxRetries = Message.MAX_RETRIES)
        if (pendingMessages.isEmpty()) return

        Log.d(TAG, "[STORE_FWD] Evaluating ${pendingMessages.size} queued/retrying messages")

        for (message in pendingMessages) {
            if (message.retryCount >= Message.MAX_RETRIES) {
                Log.w(TAG, "[STORE_FWD] Message ${message.messageId} reached max retries (${Message.MAX_RETRIES}). Marking FAILED.")
                messageRepository.updateMessageStatus(message.messageId, MessageStatus.FAILED)
                continue
            }

            // Check if route exists to destination
            val route = BfsRouter.findShortestRoute(graph, localNodeId, message.destinationId)
            if (route != null) {
                Log.d(TAG, "[STORE_FWD] Route available for ${message.destinationId}. Retrying transmission (Attempt ${message.retryCount + 1})...")
                messageRepository.updateMessageStatus(message.messageId, MessageStatus.RETRYING, retryIncrement = true)

                messageForwarder.sendOutgoingMessage(message) { newStatus ->
                    Log.d(TAG, "[STORE_FWD] Retry result for ${message.messageId}: $newStatus")
                }
            } else {
                Log.d(TAG, "[STORE_FWD] Still no route to ${message.destinationId}. Keeping QUEUED.")
            }
        }
    }

    fun triggerImmediateCheck() {
        scope.launch {
            processPendingRetries()
        }
    }
}
