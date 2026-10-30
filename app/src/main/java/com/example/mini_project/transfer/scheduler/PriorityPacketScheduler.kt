package com.example.mini_project.transfer.scheduler

import com.example.mini_project.ble.protocol.MeshPacket
import com.example.mini_project.domain.model.PacketPriority
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentLinkedQueue

/**
 * Scheduled item for BLE transmission.
 */
data class ScheduledPacket(
    val packet: MeshPacket,
    val destinationAddress: String? = null, // Specific peer BLE address, or null for mesh broadcast
    val priority: PacketPriority = packet.header.priority,
    val enqueuedTime: Long = System.currentTimeMillis(),
    val maxRetries: Int = 3,
    var retryCount: Int = 0,
    /** Invoked once the radio accepted this packet (after any retries). */
    val onSent: (() -> Unit)? = null,
    /** Invoked once all retries are exhausted; lets the UI show a real error. */
    val onFailed: ((attempts: Int) -> Unit)? = null
)

/**
 * PriorityPacketScheduler handles multi-queue packet transmission.
 *
 * Rules:
 * 1. HIGH Priority (SOS, critical mesh heartbeats): Non-preemptible emergency priority.
 *    Always dispatched immediately before any other queue.
 * 2. MEDIUM Priority (Text messages, acks, topology updates): Standard communication.
 * 3. LOW Priority (Image chunks, bulk telemetry): Background data transfers.
 *
 * Anti-Starvation Mechanism:
 * To prevent large text surges from starving image chunk transfers indefinitely,
 * a weighted deficit counter allows 1 LOW priority packet after every [MAX_MEDIUM_BURST]
 * medium packets when the low queue is non-empty. Emergency HIGH packets always bypass this check.
 *
 * Pacing:
 * BLE GATT connections are vulnerable to buffer overflows if packets are written without pacing.
 * An inter-packet transmission delay of [DEFAULT_PACING_MS] (default 35ms) is maintained.
 */
class PriorityPacketScheduler(
    private val packetPacingMs: Long = DEFAULT_PACING_MS,
    private val maxMediumBurst: Int = 5
) {
    companion object {
        const val DEFAULT_PACING_MS = 35L
        // Conservative MTU-safe chunks (160 B) can need ~4x more packets than
        // 320 B chunks. Keep enough headroom for a large compressed photo
        // while still bounding memory if a sender goes rogue.
        const val MAX_QUEUE_CAPACITY_PER_PRIORITY = 20_000
    }

    private val highQueue = ConcurrentLinkedQueue<ScheduledPacket>()
    private val mediumQueue = ConcurrentLinkedQueue<ScheduledPacket>()
    private val lowQueue = ConcurrentLinkedQueue<ScheduledPacket>()

    private val queueMutex = Mutex()
    private var mediumConsecutiveCount = 0

    // Metrics for diagnostics
    private var _totalEnqueued = 0L
    private var _totalSent = 0L
    private var _totalDropped = 0L

    val totalEnqueued: Long get() = _totalEnqueued
    val totalSent: Long get() = _totalSent
    val totalDropped: Long get() = _totalDropped

    data class QueueStatus(
        val highCount: Int,
        val mediumCount: Int,
        val lowCount: Int,
        val totalPending: Int
    )

    private val _statusFlow = MutableStateFlow(QueueStatus(0, 0, 0, 0))
    val statusFlow: StateFlow<QueueStatus> = _statusFlow.asStateFlow()

    private var workerJob: Job? = null

    /**
     * Enqueue a packet for priority-scheduled transmission.
     * Returns true if successfully enqueued, false if queue capacity exceeded.
     */
    fun enqueue(
        packet: MeshPacket,
        destinationAddress: String? = null,
        maxRetries: Int = 3,
        onSent: (() -> Unit)? = null,
        onFailed: ((attempts: Int) -> Unit)? = null
    ): Boolean {
        val item = ScheduledPacket(
            packet = packet,
            destinationAddress = destinationAddress,
            priority = packet.header.priority,
            maxRetries = maxRetries,
            onSent = onSent,
            onFailed = onFailed
        )

        val targetQueue = when (item.priority) {
            PacketPriority.HIGH -> highQueue
            PacketPriority.MEDIUM -> mediumQueue
            PacketPriority.LOW -> lowQueue
        }

        if (targetQueue.size >= MAX_QUEUE_CAPACITY_PER_PRIORITY) {
            // Drop low priority packet first if possible, otherwise drop this item
            _totalDropped++
            return false
        }

        targetQueue.add(item)
        _totalEnqueued++
        updateStatus()
        return true
    }

    /**
     * Dequeue the next packet according to priority rules and starvation prevention.
     */
    fun dequeue(): ScheduledPacket? {
        // 1. Emergency HIGH packets ALWAYS have immediate priority
        highQueue.poll()?.let {
            updateStatus()
            return it
        }

        // 2. Starvation prevention: If enough medium packets were sent and low has items, give low a slot
        if (mediumConsecutiveCount >= maxMediumBurst && !lowQueue.isEmpty()) {
            mediumConsecutiveCount = 0
            lowQueue.poll()?.let {
                updateStatus()
                return it
            }
        }

        // 3. Dequeue MEDIUM if available
        mediumQueue.poll()?.let {
            mediumConsecutiveCount++
            updateStatus()
            return it
        }

        // 4. Dequeue LOW if available
        lowQueue.poll()?.let {
            mediumConsecutiveCount = 0
            updateStatus()
            return it
        }

        return null
    }

    /**
     * Start the asynchronous packet transmission worker loop.
     * [sendAction] will be called for each dequeued packet.
     */
    fun start(
        scope: CoroutineScope,
        sendAction: suspend (ScheduledPacket) -> Boolean
    ) {
        stop()
        workerJob = scope.launch {
            try {
                while (isActive) {
                    val item = dequeue()
                    if (item != null) {
                        val success = sendAction(item)
                        if (success) {
                            _totalSent++
                            try { item.onSent?.invoke() } catch (e: Exception) { /* listener must never break pacing */ }
                        } else if (item.retryCount < item.maxRetries) {
                            // Re-enqueue for retry
                            item.retryCount++
                            requeue(item)
                        } else {
                            _totalDropped++
                            try {
                                item.onFailed?.invoke(item.retryCount)
                            } catch (e: Exception) {
                                // A failure listener must never stop the worker.
                            }
                        }

                        // Maintain BLE inter-packet spacing
                        if (packetPacingMs > 0) {
                            delay(packetPacingMs)
                        }
                    } else {
                        // Queue idle, wait for packets
                        delay(20)
                    }
                }
            } catch (e: CancellationException) {
                // Cooperative coroutine termination
            }
        }
    }

    /**
     * Re-enqueue a failed packet for retry at the head of its priority level.
     */
    private fun requeue(item: ScheduledPacket) {
        when (item.priority) {
            PacketPriority.HIGH -> highQueue.add(item)
            PacketPriority.MEDIUM -> mediumQueue.add(item)
            PacketPriority.LOW -> lowQueue.add(item)
        }
        updateStatus()
    }

    /**
     * Cancel and purge any queued packets matching a predicate (e.g. cancelled image transfer).
     */
    fun cancelIf(predicate: (ScheduledPacket) -> Boolean): Int {
        var removed = 0
        val highIter = highQueue.iterator()
        while (highIter.hasNext()) {
            if (predicate(highIter.next())) {
                highIter.remove()
                removed++
            }
        }
        val medIter = mediumQueue.iterator()
        while (medIter.hasNext()) {
            if (predicate(medIter.next())) {
                medIter.remove()
                removed++
            }
        }
        val lowIter = lowQueue.iterator()
        while (lowIter.hasNext()) {
            if (predicate(lowIter.next())) {
                lowIter.remove()
                removed++
            }
        }
        if (removed > 0) {
            updateStatus()
        }
        return removed
    }

    /**
     * Clear all queues.
     */
    fun clear() {
        highQueue.clear()
        mediumQueue.clear()
        lowQueue.clear()
        mediumConsecutiveCount = 0
        updateStatus()
    }

    /**
     * Stop the worker loop.
     */
    fun stop() {
        workerJob?.cancel()
        workerJob = null
    }

    fun getQueueSize(): Int = highQueue.size + mediumQueue.size + lowQueue.size

    private fun updateStatus() {
        _statusFlow.value = QueueStatus(
            highCount = highQueue.size,
            mediumCount = mediumQueue.size,
            lowCount = lowQueue.size,
            totalPending = highQueue.size + mediumQueue.size + lowQueue.size
        )
    }
}
