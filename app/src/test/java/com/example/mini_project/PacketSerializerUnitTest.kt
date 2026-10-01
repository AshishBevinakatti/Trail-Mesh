package com.example.mini_project

import com.example.mini_project.ble.protocol.MeshPacket
import com.example.mini_project.ble.protocol.PacketHeader
import com.example.mini_project.ble.protocol.PacketSerializer
import com.example.mini_project.domain.model.MessageType
import com.example.mini_project.domain.model.PacketPriority
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets
import java.util.UUID

class PacketSerializerUnitTest {

    @Test
    fun testTextPacketSerializationRoundtrip() {
        val payload = "Hello from Basecamp! We have set up camp near the ridge.".toByteArray(StandardCharsets.UTF_8)
        val original = MeshPacket.create(
            type = MessageType.TEXT,
            messageId = UUID.randomUUID(),
            sourceId = "TM-ALICE",
            destinationId = "TM-BOB",
            trekId = "TRK-EXP1",
            ttl = 8,
            priority = PacketPriority.MEDIUM,
            payload = payload
        )

        val serialized = PacketSerializer.serialize(original)
        assertTrue(serialized.size > PacketHeader.HEADER_SIZE)

        val deserialized = PacketSerializer.deserialize(serialized)
        assertNotNull(deserialized)
        assertEquals(original.header.type, deserialized!!.header.type)
        assertEquals(original.header.messageId, deserialized.header.messageId)
        assertEquals(original.header.sourceId, deserialized.header.sourceId)
        assertEquals(original.header.destinationId, deserialized.header.destinationId)
        assertEquals(original.header.trekId, deserialized.header.trekId)
        assertEquals(original.header.ttl, deserialized.header.ttl)
        assertEquals(original.header.priority, deserialized.header.priority)
        assertEquals(original.header.checksum, deserialized.header.checksum)
        assertTrue(original.payload.contentEquals(deserialized.payload))

    }

    @Test
    fun testSosPacketPriorityAndIntegrity() {
        val payload = "EMERGENCY: Member down with ankle injury near marker 14".toByteArray(StandardCharsets.UTF_8)
        val sosPacket = MeshPacket.create(
            type = MessageType.SOS,
            messageId = UUID.randomUUID(),
            sourceId = "TM-JOHN",
            destinationId = "BROADCAST",
            trekId = "TRK-ROOPKUND",
            ttl = 16,
            priority = PacketPriority.HIGH,
            payload = payload
        )

        val bytes = PacketSerializer.serialize(sosPacket)
        val unpacked = PacketSerializer.deserialize(bytes)

        assertNotNull(unpacked)
        assertEquals(MessageType.SOS, unpacked!!.header.type)
        assertEquals(PacketPriority.HIGH, unpacked.header.priority)
        assertEquals("BROADCAST", unpacked.header.destinationId)
        assertEquals(16.toByte(), unpacked.header.ttl)
        assertTrue(unpacked.isChecksumValid())

    }

    @Test
    fun testImageChunkSequencing() {
        val chunkData = byteArrayOf(0x01, 0x02, 0x03, 0x04, 0x05, 0x06, 0x07, 0x08)
        val chunkPacket = MeshPacket.create(
            type = MessageType.IMAGE_CHUNK,
            messageId = UUID.randomUUID(),
            sourceId = "TM-SENDER",
            destinationId = "TM-RECV",
            trekId = "TRK-1",
            priority = PacketPriority.LOW,
            sequenceNumber = 4,
            totalChunks = 12,
            payload = chunkData
        )

        val bytes = PacketSerializer.serialize(chunkPacket)
        val parsed = PacketSerializer.deserialize(bytes)

        assertNotNull(parsed)
        assertEquals(4.toShort(), parsed!!.header.sequenceNumber)
        assertEquals(12.toShort(), parsed.header.totalChunks)
        assertEquals(PacketPriority.LOW, parsed.header.priority)

    }

    @Test
    fun testCorruptionDetectionRejectsBadPacket() {
        val payload = "Original intact message".toByteArray(StandardCharsets.UTF_8)
        val packet = MeshPacket.create(
            type = MessageType.TEXT,
            sourceId = "A",
            destinationId = "B",
            trekId = "T",
            payload = payload
        )

        val serialized = PacketSerializer.serialize(packet)

        // Corrupt one bit in the payload data
        serialized[serialized.size - 1] = (serialized[serialized.size - 1] + 1).toByte()

        // Deserializer must detect CRC mismatch and return null
        val corruptedResult = PacketSerializer.deserialize(serialized)
        assertNull("Corrupted packet must be rejected", corruptedResult)
    }

    @Test
    fun testInvalidMagicBytesRejected() {
        val payload = "Testing".toByteArray()
        val packet = MeshPacket.create(
            type = MessageType.TEXT,
            sourceId = "A",
            destinationId = "B",
            trekId = "T",
            payload = payload
        )

        val bytes = PacketSerializer.serialize(packet)
        // Alter magic bytes
        bytes[0] = 0x00
        bytes[1] = 0x00

        assertNull(PacketSerializer.deserialize(bytes))
    }

    @Test
    fun testTtlDecrement() {
        val packet = MeshPacket.create(
            type = MessageType.TEXT,
            sourceId = "A",
            destinationId = "D",
            trekId = "T",
            ttl = 2,
            payload = "Hop test".toByteArray()
        )

        val hop1 = packet.withDecrementedTtl()
        assertNotNull(hop1)
        assertEquals(1.toByte(), hop1!!.header.ttl)


        val hop2 = hop1?.withDecrementedTtl()
        // When TTL decrements from 1 to 0, it expires and returns null
        assertNull(hop2)
    }
}
