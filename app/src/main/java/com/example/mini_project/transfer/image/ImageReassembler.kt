package com.example.mini_project.transfer.image

import com.example.mini_project.ble.protocol.MeshPacket
import com.example.mini_project.domain.model.TransferStatus
import java.io.ByteArrayOutputStream
import java.util.concurrent.ConcurrentHashMap

/**
 * State of an incoming image reassembly session.
 */
data class ReassemblySession(
    val transferId: String,
    val sourceId: String,
    val destinationId: String,
    val trekId: String,
    val totalChunks: Int,
    val totalBytes: Int,
    val expectedSha256: String,
    val chunks: MutableMap<Int, ByteArray> = ConcurrentHashMap(),
    var status: TransferStatus = TransferStatus.IN_PROGRESS,
    val startTime: Long = System.currentTimeMillis(),
    var lastUpdated: Long = System.currentTimeMillis()
) {
    val progressPercent: Int
        get() = if (totalChunks <= 0) 0 else ((chunks.size.toFloat() / totalChunks) * 100).toInt()

    val isComplete: Boolean
        get() = totalChunks > 0 && chunks.size >= totalChunks

    fun getMissingChunkIndices(): List<Int> {
        val missing = mutableListOf<Int>()
        for (i in 0 until totalChunks) {
            if (!chunks.containsKey(i)) {
                missing.add(i)
            }
        }
        return missing
    }
}

/**
 * ImageReassembler manages incoming chunk sequences, tracks progress, detects
 * missing chunks for selective retransmission, and verifies SHA-256 integrity
 * upon final assembly.
 *
 * Chunks arriving before their IMAGE_START (possible after multi-hop relays)
 * are buffered and applied when the start packet arrives.
 */
class ImageReassembler {
    private val sessions = ConcurrentHashMap<String, ReassemblySession>()
    private val earlyChunks = ConcurrentHashMap<String, MutableMap<Int, ByteArray>>()

    /**
     * Start a new reassembly session from an IMAGE_START packet.
     */
    fun onStartPacket(packet: MeshPacket): ReassemblySession? {
        val metadataStr = String(packet.payload, Charsets.UTF_8)
        val parts = metadataStr.split("|")
        if (parts.size < 4) return null

        val transferId = parts[0]
        val totalChunks = parts[1].toIntOrNull() ?: return null
        val totalBytes = parts[2].toIntOrNull() ?: return null
        val expectedSha256 = parts[3]
        if (totalChunks <= 0 || totalChunks > MAX_CHUNKS || totalBytes < 0) return null

        val session = ReassemblySession(
            transferId = transferId,
            sourceId = packet.header.sourceId.trim(),
            destinationId = packet.header.destinationId.trim(),
            trekId = packet.header.trekId.trim(),
            totalChunks = totalChunks,
            totalBytes = totalBytes,
            expectedSha256 = expectedSha256
        )
        // Apply any chunks that raced ahead of the start metadata.
        earlyChunks.remove(transferId)?.forEach { (seq, bytes) ->
            if (seq in 0 until totalChunks) session.chunks[seq] = bytes
        }
        if (session.isComplete) session.status = TransferStatus.COMPLETED
        sessions[transferId] = session
        return session
    }

    /**
     * Process an incoming IMAGE_CHUNK packet.
     * Returns the updated session and whether all chunks have been received.
     */
    fun onChunkPacket(packet: MeshPacket): Pair<ReassemblySession, Boolean>? {
        val transferId = packet.header.messageId.toString()
        val seq = packet.header.sequenceNumber.toInt()

        val session = sessions[transferId]
        if (session == null) {
            // Buffer for a short while; IMAGE_START may arrive behind this
            // chunk when packets take different relay paths.
            if (seq >= 0) {
                val pending = earlyChunks.getOrPut(transferId) { ConcurrentHashMap() }
                if (pending.size < MAX_EARLY_CHUNKS) pending[seq] = packet.payload
            }
            return null
        }
        if (seq < 0 || seq >= session.totalChunks) return Pair(session, session.isComplete)
        if (!session.chunks.containsKey(seq)) {
            session.chunks[seq] = packet.payload
            session.lastUpdated = System.currentTimeMillis()
        }

        val complete = session.isComplete
        if (complete) {
            session.status = TransferStatus.COMPLETED
        }
        return Pair(session, complete)
    }

    /**
     * Handle IMAGE_END. Completion is normally detected on the last chunk, but
     * END also covers senders that omit a chunk or finish out of order.
     */
    fun onEndPacket(packet: MeshPacket): Pair<ReassemblySession, Boolean>? {
        val transferId = packet.header.messageId.toString()
        val session = sessions[transferId] ?: return null
        val complete = session.isComplete
        if (!complete) session.status = TransferStatus.IN_PROGRESS
        return Pair(session, complete)
    }

    /**
     * Assemble all received chunks in order and verify end-to-end SHA-256 checksum integrity.
     * Returns reassembled ByteArray on success, or null if incomplete or corrupt.
     */
    fun assemble(transferId: String): ByteArray? {
        val session = sessions[transferId] ?: return null
        if (!session.isComplete) return null

        val out = ByteArrayOutputStream(session.totalBytes.coerceAtLeast(0))
        for (i in 0 until session.totalChunks) {
            val chunk = session.chunks[i] ?: return null
            out.write(chunk)
        }
        val fullData = out.toByteArray()

        // Verify SHA-256 integrity
        val actualHash = ImageChunker.computeSha256(fullData)
        return if (actualHash.equals(session.expectedSha256, ignoreCase = true)) {
            session.status = TransferStatus.COMPLETED
            fullData
        } else {
            session.status = TransferStatus.FAILED
            null
        }
    }

    fun getSession(transferId: String): ReassemblySession? = sessions[transferId]

    fun getAllSessions(): List<ReassemblySession> = sessions.values.toList()

    fun remove(transferId: String) {
        sessions.remove(transferId)
        earlyChunks.remove(transferId)
    }

    fun clear() {
        sessions.clear()
        earlyChunks.clear()
    }

    companion object {
        // 5 MB compressed ceiling / smallest sane chunk. Guards against a
        // malicious or corrupt start packet allocating absurd buffers.
        private const val MAX_CHUNKS = 32_000
        private const val MAX_EARLY_CHUNKS = 4096
    }
}
