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
    val startTime: Long = System.currentTimeMillis()
) {
    val progressPercent: Int
        get() = if (totalChunks <= 0) 0 else ((chunks.size.toFloat() / totalChunks) * 100).toInt()

    val isComplete: Boolean
        get() = chunks.size == totalChunks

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
 * ImageReassembler manages incoming chunk sequences, tracks progress, detects missing
 * chunks for selective retransmission, and verifies SHA-256 integrity upon final assembly.
 */
class ImageReassembler {
    private val sessions = ConcurrentHashMap<String, ReassemblySession>()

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

        val session = ReassemblySession(
            transferId = transferId,
            sourceId = packet.header.sourceId.trim(),
            destinationId = packet.header.destinationId.trim(),
            trekId = packet.header.trekId.trim(),
            totalChunks = totalChunks,
            totalBytes = totalBytes,
            expectedSha256 = expectedSha256
        )
        sessions[transferId] = session
        return session
    }

    /**
     * Process an incoming IMAGE_CHUNK packet.
     * Returns the updated session and whether all chunks have been received.
     */
    fun onChunkPacket(packet: MeshPacket): Pair<ReassemblySession, Boolean>? {
        val transferId = packet.header.messageId.toString()
        val session = sessions[transferId] ?: return null

        val seq = packet.header.sequenceNumber.toInt()
        session.chunks[seq] = packet.payload

        val complete = session.isComplete
        if (complete) {
            session.status = TransferStatus.COMPLETED
        }
        return Pair(session, complete)
    }

    /**
     * Assemble all received chunks in order and verify end-to-end SHA-256 checksum integrity.
     * Returns reassembled ByteArray on success, or null if incomplete or corrupt.
     */
    fun assemble(transferId: String): ByteArray? {
        val session = sessions[transferId] ?: return null
        if (!session.isComplete) return null

        val out = ByteArrayOutputStream(session.totalBytes)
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

    fun clear() = sessions.clear()
}
