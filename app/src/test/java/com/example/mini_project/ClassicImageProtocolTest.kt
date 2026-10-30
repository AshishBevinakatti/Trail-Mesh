package com.example.mini_project

import com.example.mini_project.transfer.classic.ClassicImageProtocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.util.UUID

class ClassicImageProtocolTest {

    private fun headerBytes(
        transferId: UUID = UUID.randomUUID(),
        totalBytes: Int = 38_000,
        checksum: String = "a".repeat(64)
    ): ByteArray {
        val output = ByteArrayOutputStream()
        val data = DataOutputStream(output)
        ClassicImageProtocol.writeImageHeader(
            output = data,
            transferId = transferId,
            senderId = "NODE_SENDER",
            receiverId = "NODE_RECEIVER",
            trekId = "TRK-ABC123",
            totalBytes = totalBytes,
            checksum = checksum
        )
        data.flush()
        return output.toByteArray()
    }

    private fun readHeader(bytes: ByteArray): ClassicImageProtocol.ImageHeader? =
        ClassicImageProtocol.readImageHeader(
            DataInputStream(ByteArrayInputStream(bytes))
        )

    @Test
    fun `image header round trips all metadata`() {
        val id = UUID.randomUUID()
        val header = readHeader(headerBytes(transferId = id, totalBytes = 123_456))

        assertEquals(id, header?.transferId)
        assertEquals("NODE_SENDER", header?.senderId)
        assertEquals("NODE_RECEIVER", header?.receiverId)
        assertEquals("TRK-ABC123", header?.trekId)
        assertEquals(123_456, header?.totalBytes)
        assertEquals("a".repeat(64), header?.checksum)
    }

    @Test
    fun `image header rejects a transfer larger than the cap`() {
        val bytes = headerBytes(totalBytes = ClassicImageProtocol.MAX_IMAGE_BYTES + 1)
        assertNull(readHeader(bytes))
    }

    @Test
    fun `image header rejects a bad magic prefix`() {
        val bytes = headerBytes()
        bytes[0] = 0
        assertNull(readHeader(bytes))
    }

    @Test
    fun `ack round trips success`() {
        val id = UUID.randomUUID()
        val output = ByteArrayOutputStream()
        val data = DataOutputStream(output)
        ClassicImageProtocol.writeAck(data, id, success = true)
        data.flush()

        val ack = ClassicImageProtocol.readAck(
            DataInputStream(ByteArrayInputStream(output.toByteArray()))
        )
        assertEquals(id, ack?.transferId)
        assertTrue(ack?.success == true)
    }

    @Test
    fun `ack round trips receiver failure`() {
        val id = UUID.randomUUID()
        val output = ByteArrayOutputStream()
        val data = DataOutputStream(output)
        ClassicImageProtocol.writeAck(data, id, success = false)
        data.flush()

        val ack = ClassicImageProtocol.readAck(
            DataInputStream(ByteArrayInputStream(output.toByteArray()))
        )
        assertEquals(id, ack?.transferId)
        assertFalse(ack?.success == true)
    }

    @Test
    fun `checksum verification detects corrupted bytes`() {
        val bytes = "compressed-jpeg-bytes".toByteArray()
        val checksum = ClassicImageProtocol.sha256Hex(bytes)

        assertTrue(ClassicImageProtocol.verifyChecksum(bytes, checksum))
        assertTrue(ClassicImageProtocol.verifyChecksum(bytes, checksum.uppercase()))

        val corrupted = bytes.copyOf().also { it[0] = (it[0] + 1).toByte() }
        assertFalse(ClassicImageProtocol.verifyChecksum(corrupted, checksum))
    }
}
