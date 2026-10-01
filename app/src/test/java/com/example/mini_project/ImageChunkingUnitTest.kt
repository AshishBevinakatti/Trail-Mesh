package com.example.mini_project

import com.example.mini_project.domain.model.MessageType
import com.example.mini_project.domain.model.PacketPriority
import com.example.mini_project.domain.model.TransferStatus
import com.example.mini_project.transfer.image.ImageChunker
import com.example.mini_project.transfer.image.ImageReassembler
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.UUID

class ImageChunkingUnitTest {

    private lateinit var reassembler: ImageReassembler

    @Before
    fun setup() {
        reassembler = ImageReassembler()
    }

    private fun generateTestData(size: Int): ByteArray {
        val data = ByteArray(size)
        for (i in 0 until size) {
            data[i] = (i % 256).toByte()
        }
        return data
    }

    @Test
    fun testChunkImageCreatesExpectedPacketSequence() {
        val testData = generateTestData(1000)
        val transferId = UUID.randomUUID()

        val packets = ImageChunker.chunkImage(
            transferId = transferId,
            sourceId = "NODE_A",
            destinationId = "NODE_B",
            trekId = "TRK_TEST",
            imageData = testData,
            chunkSize = 300
        )

        // 1000 bytes with chunkSize 300 = 4 chunks (300, 300, 300, 100)
        // Total packets = 1 START + 4 CHUNK + 1 END = 6 packets
        assertEquals(6, packets.size)

        // Verify START packet
        val start = packets[0]
        assertEquals(MessageType.IMAGE_START, start.header.type)
        assertEquals(PacketPriority.LOW, start.header.priority)

        // Verify CHUNK packets
        val chunks = packets.subList(1, 5)
        assertEquals(4, chunks.size)
        assertEquals(300, chunks[0].payload.size)
        assertEquals(300, chunks[1].payload.size)
        assertEquals(300, chunks[2].payload.size)
        assertEquals(100, chunks[3].payload.size)

        for (i in chunks.indices) {
            assertEquals(MessageType.IMAGE_CHUNK, chunks[i].header.type)
            assertEquals(i.toShort(), chunks[i].header.sequenceNumber)
            assertEquals(4.toShort(), chunks[i].header.totalChunks)
            assertEquals(PacketPriority.LOW, chunks[i].header.priority)
        }

        // Verify END packet
        val end = packets.last()
        assertEquals(MessageType.IMAGE_END, end.header.type)
        assertEquals(PacketPriority.LOW, end.header.priority)
    }

    @Test
    fun testReassemblyInOrder() {
        val originalData = generateTestData(850)
        val transferId = UUID.randomUUID()

        val packets = ImageChunker.chunkImage(
            transferId = transferId,
            sourceId = "NODE_A",
            destinationId = "NODE_B",
            trekId = "TRK_TEST",
            imageData = originalData,
            chunkSize = 250
        )

        // 1. Process START
        val session = reassembler.onStartPacket(packets[0])
        assertNotNull(session)
        assertEquals(4, session!!.totalChunks)
        assertEquals(850, session.totalBytes)
        assertEquals(0, session.progressPercent)

        // 2. Process all chunks in order
        for (i in 1..4) {
            val result = reassembler.onChunkPacket(packets[i])
            assertNotNull(result)
        }

        assertTrue(session.isComplete)
        assertEquals(100, session.progressPercent)

        // 3. Assemble and verify integrity
        val reassembled = reassembler.assemble(transferId.toString())
        assertNotNull(reassembled)
        assertArrayEquals(originalData, reassembled)
        assertEquals(TransferStatus.COMPLETED, session.status)
    }

    @Test
    fun testReassemblyOutOfOrder() {
        val originalData = generateTestData(600)
        val transferId = UUID.randomUUID()

        val packets = ImageChunker.chunkImage(
            transferId = transferId,
            sourceId = "NODE_A",
            destinationId = "NODE_B",
            trekId = "TRK_TEST",
            imageData = originalData,
            chunkSize = 200
        )
        // 3 chunks: index 1 is chunk 0, index 2 is chunk 1, index 3 is chunk 2

        reassembler.onStartPacket(packets[0])

        // Feed chunks scrambled: chunk 2, chunk 0, chunk 1
        reassembler.onChunkPacket(packets[3]) // chunk 2
        reassembler.onChunkPacket(packets[1]) // chunk 0
        reassembler.onChunkPacket(packets[2]) // chunk 1

        val session = reassembler.getSession(transferId.toString())
        assertNotNull(session)
        assertTrue(session!!.isComplete)

        val assembled = reassembler.assemble(transferId.toString())
        assertNotNull(assembled)
        assertArrayEquals(originalData, assembled)
    }

    @Test
    fun testMissingChunkDetection() {
        val originalData = generateTestData(900)
        val transferId = UUID.randomUUID()

        val packets = ImageChunker.chunkImage(
            transferId = transferId,
            sourceId = "NODE_A",
            destinationId = "NODE_B",
            trekId = "TRK_TEST",
            imageData = originalData,
            chunkSize = 300
        )
        // 3 chunks: chunk 0, chunk 1, chunk 2

        reassembler.onStartPacket(packets[0])

        // Only feed chunk 0 and chunk 2 (skip chunk 1)
        reassembler.onChunkPacket(packets[1]) // chunk 0
        reassembler.onChunkPacket(packets[3]) // chunk 2

        val session = reassembler.getSession(transferId.toString())
        assertNotNull(session)
        assertFalse(session!!.isComplete)

        val missing = session.getMissingChunkIndices()
        assertEquals(listOf(1), missing)

        // assemble should return null when incomplete
        val assembled = reassembler.assemble(transferId.toString())
        assertNull(assembled)
    }

    @Test
    fun testSha256CorruptionRejection() {
        val originalData = generateTestData(500)
        val transferId = UUID.randomUUID()

        val packets = ImageChunker.chunkImage(
            transferId = transferId,
            sourceId = "NODE_A",
            destinationId = "NODE_B",
            trekId = "TRK_TEST",
            imageData = originalData,
            chunkSize = 250
        )
        // 2 chunks: chunk 0, chunk 1

        reassembler.onStartPacket(packets[0])

        // Feed chunk 0
        reassembler.onChunkPacket(packets[1])

        // Corrupt 1 byte in chunk 1 payload
        val corruptedChunkPacket = packets[2]
        val tamperedPayload = corruptedChunkPacket.payload.clone()
        tamperedPayload[10] = (tamperedPayload[10] + 1).toByte()

        val tamperedPacket = corruptedChunkPacket.copy(payload = tamperedPayload)
        reassembler.onChunkPacket(tamperedPacket)

        val session = reassembler.getSession(transferId.toString())
        assertNotNull(session)
        assertTrue(session!!.isComplete) // received all 2 chunks

        // Assemble should fail SHA-256 verification and return null!
        val assembled = reassembler.assemble(transferId.toString())
        assertNull(assembled)
        assertEquals(TransferStatus.FAILED, session.status)
    }
}
