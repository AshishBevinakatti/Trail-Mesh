package com.example.mini_project.ble.protocol

import com.example.mini_project.domain.model.MessageType
import com.example.mini_project.domain.model.PacketPriority
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.util.UUID

object PacketSerializer {

    fun serialize(packet: MeshPacket): ByteArray {
        val totalSize = PacketHeader.HEADER_SIZE + packet.payload.size
        val buffer = ByteBuffer.allocate(totalSize)

        val header = packet.header
        buffer.putShort(header.magic)
        buffer.put(header.version)
        buffer.put(header.type.ordinal.toByte())

        // 16 bytes for UUID
        buffer.putLong(header.messageId.mostSignificantBits)
        buffer.putLong(header.messageId.leastSignificantBits)

        // 12 bytes each for source, destination, trek
        buffer.put(encodeFixedString(header.sourceId, PacketHeader.NODE_ID_FIELD_LEN))
        buffer.put(encodeFixedString(header.destinationId, PacketHeader.NODE_ID_FIELD_LEN))
        buffer.put(encodeFixedString(header.trekId, PacketHeader.NODE_ID_FIELD_LEN))

        buffer.put(header.ttl)
        buffer.put(header.priority.level.toByte())
        buffer.putShort(header.sequenceNumber)
        buffer.putShort(header.totalChunks)
        buffer.putShort(header.payloadLength)
        buffer.putLong(header.checksum)

        // Payload
        buffer.put(packet.payload)

        return buffer.array()
    }

    fun deserialize(bytes: ByteArray): MeshPacket? {
        if (bytes.size < PacketHeader.HEADER_SIZE) return null

        val buffer = ByteBuffer.wrap(bytes)

        val magic = buffer.getShort()
        if (magic != PacketHeader.MAGIC_NUMBER) {
            return null // Invalid magic bytes
        }

        val version = buffer.get()
        if (version != PacketHeader.PROTOCOL_VERSION) {
            return null // Incompatible protocol version
        }

        val typeOrdinal = buffer.get().toInt() and 0xFF
        val type = MessageType.values().getOrNull(typeOrdinal) ?: return null

        val mostSig = buffer.getLong()
        val leastSig = buffer.getLong()
        val messageId = UUID(mostSig, leastSig)

        val sourceBytes = ByteArray(PacketHeader.NODE_ID_FIELD_LEN)
        buffer.get(sourceBytes)
        val sourceId = decodeFixedString(sourceBytes)

        val destBytes = ByteArray(PacketHeader.NODE_ID_FIELD_LEN)
        buffer.get(destBytes)
        val destinationId = decodeFixedString(destBytes)

        val trekBytes = ByteArray(PacketHeader.NODE_ID_FIELD_LEN)
        buffer.get(trekBytes)
        val trekId = decodeFixedString(trekBytes)

        val ttl = buffer.get()
        val priorityLevel = buffer.get().toInt() and 0xFF
        val priority = PacketPriority.fromLevel(priorityLevel)

        val seqNum = buffer.getShort()
        val totalChunks = buffer.getShort()
        val payloadLength = buffer.getShort().toInt() and 0xFFFF
        val checksum = buffer.getLong()

        if (buffer.remaining() < payloadLength) {
            return null // Truncated payload
        }

        val payload = ByteArray(payloadLength)
        buffer.get(payload)

        val header = PacketHeader(
            magic = magic,
            version = version,
            type = type,
            messageId = messageId,
            sourceId = sourceId,
            destinationId = destinationId,
            trekId = trekId,
            ttl = ttl,
            priority = priority,
            sequenceNumber = seqNum,
            totalChunks = totalChunks,
            payloadLength = payloadLength.toShort(),
            checksum = checksum
        )

        val packet = MeshPacket(header, payload)
        if (!packet.isChecksumValid()) {
            return null // Payload corrupted in transit
        }

        return packet
    }

    private fun encodeFixedString(str: String, len: Int): ByteArray {
        val raw = str.toByteArray(StandardCharsets.UTF_8).take(len).toByteArray()
        val padded = ByteArray(len) { ' '.code.toByte() }
        System.arraycopy(raw, 0, padded, 0, raw.size)
        return padded
    }

    private fun decodeFixedString(bytes: ByteArray): String {
        return String(bytes, StandardCharsets.UTF_8).trim()
    }
}
