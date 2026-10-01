package com.example.mini_project.ble.protocol

import com.example.mini_project.domain.model.MessageType
import com.example.mini_project.domain.model.PacketPriority
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.util.UUID
import java.util.zip.CRC32

data class PacketHeader(
    val magic: Short = MAGIC_NUMBER,
    val version: Byte = PROTOCOL_VERSION,
    val type: MessageType,
    val messageId: UUID,
    val sourceId: String,          // Fixed 12-char string, padded/truncated
    val destinationId: String,     // Fixed 12-char string or "BROADCAST   "
    val trekId: String,            // Fixed 12-char string, padded/truncated
    val ttl: Byte,
    val priority: PacketPriority,
    val sequenceNumber: Short = 0,
    val totalChunks: Short = 1,
    val payloadLength: Short,
    val checksum: Long             // CRC-32 over payload
) {
    companion object {
        const val MAGIC_NUMBER: Short = 0x544D // 'T','M'
        const val PROTOCOL_VERSION: Byte = 0x01
        const val NODE_ID_FIELD_LEN = 12
        const val HEADER_SIZE = 2 + 1 + 1 + 16 + (3 * NODE_ID_FIELD_LEN) + 1 + 1 + 2 + 2 + 2 + 8 // 71 bytes
    }
}

data class MeshPacket(
    val header: PacketHeader,
    val payload: ByteArray
) {
    companion object {
        fun create(
            type: MessageType,
            messageId: UUID = UUID.randomUUID(),
            sourceId: String,
            destinationId: String,
            trekId: String,
            ttl: Int = 8,
            priority: PacketPriority = PacketPriority.MEDIUM,
            sequenceNumber: Int = 0,
            totalChunks: Int = 1,
            payload: ByteArray
        ): MeshPacket {
            val crc = CRC32()
            crc.update(payload)
            val checksum = crc.value

            val header = PacketHeader(
                type = type,
                messageId = messageId,
                sourceId = sourceId.take(PacketHeader.NODE_ID_FIELD_LEN),
                destinationId = destinationId.take(PacketHeader.NODE_ID_FIELD_LEN),
                trekId = trekId.take(PacketHeader.NODE_ID_FIELD_LEN),
                ttl = ttl.coerceIn(0, 32).toByte(),
                priority = priority,
                sequenceNumber = sequenceNumber.toShort(),
                totalChunks = totalChunks.toShort(),
                payloadLength = payload.size.toShort(),
                checksum = checksum
            )

            return MeshPacket(header, payload)
        }
    }

    fun isChecksumValid(): Boolean {
        val crc = CRC32()
        crc.update(payload)
        return crc.value == header.checksum
    }

    fun withDecrementedTtl(): MeshPacket? {
        val newTtl = (header.ttl - 1).toByte()
        if (newTtl <= 0) return null // Dropped due to TTL expiration
        return copy(header = header.copy(ttl = newTtl))
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false

        other as MeshPacket
        return header == other.header && payload.contentEquals(other.payload)
    }

    override fun hashCode(): Int {
        var result = header.hashCode()
        result = 31 * result + payload.contentHashCode()
        return result
    }
}
