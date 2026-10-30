package com.example.mini_project.transfer.image

import com.example.mini_project.ble.protocol.MeshPacket
import com.example.mini_project.domain.model.MessageType
import com.example.mini_project.domain.model.PacketPriority
import java.security.MessageDigest
import java.util.UUID

/**
 * ImageChunker handles splitting compressed binary image payloads into size-bounded
 * packets suitable for transmission over BLE GATT characteristics.
 */
object ImageChunker {
    /**
     * 320 bytes fits comfortably within negotiated 512-byte MTU when combined
     * with the 72-byte MeshPacket header and transport overhead.
     */
    const val DEFAULT_CHUNK_SIZE = 320
    const val MAX_IMAGE_BYTES = 5 * 1024 * 1024
    const val MAX_CHUNKS = 32_000

    /** Compute hex-encoded SHA-256 checksum for image integrity verification. */
    fun computeSha256(data: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val hash = digest.digest(data)
        return hash.joinToString("") { "%02x".format(it) }
    }

    /**
     * Splits binary image data into:
     * 1. IMAGE_START packet: Contains transferId, totalChunks, totalBytes, SHA-256
     * 2. Sequence of IMAGE_CHUNK packets: numbered from 0 to totalChunks - 1
     * 3. IMAGE_END packet: signals transfer completion
     */
    fun chunkImage(
        transferId: UUID = UUID.randomUUID(),
        sourceId: String,
        destinationId: String,
        trekId: String,
        imageData: ByteArray,
        chunkSize: Int = DEFAULT_CHUNK_SIZE
    ): List<MeshPacket> {
        require(chunkSize > 0) { "chunkSize must be > 0" }
        require(imageData.isNotEmpty()) { "imageData must not be empty" }
        require(imageData.size <= MAX_IMAGE_BYTES) {
            "Image is too large for mesh transfer (${imageData.size} bytes > $MAX_IMAGE_BYTES)"
        }
        val sha256 = computeSha256(imageData)
        val numChunks = (imageData.size + chunkSize - 1) / chunkSize
        require(numChunks <= MAX_CHUNKS) {
            "Image needs too many chunks ($numChunks > $MAX_CHUNKS); increase chunk size"
        }
        val packets = mutableListOf<MeshPacket>()

        // 1. IMAGE_START packet
        val metadataPayload = "$transferId|$numChunks|${imageData.size}|$sha256".toByteArray(Charsets.UTF_8)
        val startPacket = MeshPacket.create(
            type = MessageType.IMAGE_START,
            messageId = transferId,
            sourceId = sourceId,
            destinationId = destinationId,
            trekId = trekId,
            ttl = 8,
            priority = PacketPriority.LOW,
            sequenceNumber = 0,
            totalChunks = numChunks,
            payload = metadataPayload
        )
        packets.add(startPacket)

        // 2. Sequence of IMAGE_CHUNK packets
        for (i in 0 until numChunks) {
            val fromIndex = i * chunkSize
            val toIndex = (fromIndex + chunkSize).coerceAtMost(imageData.size)
            val chunkBytes = imageData.copyOfRange(fromIndex, toIndex)

            val chunkPacket = MeshPacket.create(
                type = MessageType.IMAGE_CHUNK,
                messageId = transferId,
                sourceId = sourceId,
                destinationId = destinationId,
                trekId = trekId,
                ttl = 8,
                priority = PacketPriority.LOW,
                sequenceNumber = i,
                totalChunks = numChunks,
                payload = chunkBytes
            )
            packets.add(chunkPacket)
        }

        // 3. IMAGE_END packet
        val endPayload = "$transferId|DONE".toByteArray(Charsets.UTF_8)
        val endPacket = MeshPacket.create(
            type = MessageType.IMAGE_END,
            messageId = transferId,
            sourceId = sourceId,
            destinationId = destinationId,
            trekId = trekId,
            ttl = 8,
            priority = PacketPriority.LOW,
            sequenceNumber = numChunks,
            totalChunks = numChunks,
            payload = endPayload
        )
        packets.add(endPacket)

        return packets
    }
}
