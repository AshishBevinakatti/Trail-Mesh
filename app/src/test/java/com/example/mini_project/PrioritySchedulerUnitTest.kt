package com.example.mini_project

import com.example.mini_project.ble.protocol.MeshPacket
import com.example.mini_project.domain.model.MessageType
import com.example.mini_project.domain.model.PacketPriority
import com.example.mini_project.transfer.scheduler.PriorityPacketScheduler
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.nio.charset.StandardCharsets
import java.util.UUID

class PrioritySchedulerUnitTest {

    private lateinit var scheduler: PriorityPacketScheduler

    @Before
    fun setup() {
        scheduler = PriorityPacketScheduler(packetPacingMs = 5L, maxMediumBurst = 3)
    }

    private fun createPacket(priority: PacketPriority, id: Long): MeshPacket {
        val payload = "Test".toByteArray(StandardCharsets.UTF_8)
        return MeshPacket.create(
            type = MessageType.TEXT,
            messageId = UUID(0L, id),
            sourceId = "NODE_A",
            destinationId = "NODE_B",
            trekId = "TRK123",
            ttl = 5,
            priority = priority,
            payload = payload
        )
    }

    @Test
    fun testHighPriorityEmergencyAlwaysDequeuedFirst() {
        // Enqueue LOW, then MEDIUM, then HIGH
        val lowPacket = createPacket(PacketPriority.LOW, 1L)
        val medPacket = createPacket(PacketPriority.MEDIUM, 2L)
        val highPacket = createPacket(PacketPriority.HIGH, 3L)

        scheduler.enqueue(lowPacket)
        scheduler.enqueue(medPacket)
        scheduler.enqueue(highPacket)

        // Dequeue should yield HIGH first
        val first = scheduler.dequeue()
        assertNotNull(first)
        assertEquals(PacketPriority.HIGH, first!!.priority)
        assertEquals(3L, first.packet.header.messageId.leastSignificantBits)

        // Then MEDIUM
        val second = scheduler.dequeue()
        assertNotNull(second)
        assertEquals(PacketPriority.MEDIUM, second!!.priority)
        assertEquals(2L, second.packet.header.messageId.leastSignificantBits)

        // Then LOW
        val third = scheduler.dequeue()
        assertNotNull(third)
        assertEquals(PacketPriority.LOW, third!!.priority)
        assertEquals(1L, third.packet.header.messageId.leastSignificantBits)
    }

    @Test
    fun testFifoWithinSamePriority() {
        val high1 = createPacket(PacketPriority.HIGH, 10L)
        val high2 = createPacket(PacketPriority.HIGH, 20L)
        val high3 = createPacket(PacketPriority.HIGH, 30L)

        scheduler.enqueue(high1)
        scheduler.enqueue(high2)
        scheduler.enqueue(high3)

        assertEquals(10L, scheduler.dequeue()!!.packet.header.messageId.leastSignificantBits)
        assertEquals(20L, scheduler.dequeue()!!.packet.header.messageId.leastSignificantBits)
        assertEquals(30L, scheduler.dequeue()!!.packet.header.messageId.leastSignificantBits)
    }

    @Test
    fun testStarvationAvoidanceForLowPriorityQueue() {
        // With maxMediumBurst = 3, after 3 medium packets, low should get a turn
        val low1 = createPacket(PacketPriority.LOW, 100L)
        val med1 = createPacket(PacketPriority.MEDIUM, 1L)
        val med2 = createPacket(PacketPriority.MEDIUM, 2L)
        val med3 = createPacket(PacketPriority.MEDIUM, 3L)
        val med4 = createPacket(PacketPriority.MEDIUM, 4L)

        scheduler.enqueue(low1)
        scheduler.enqueue(med1)
        scheduler.enqueue(med2)
        scheduler.enqueue(med3)
        scheduler.enqueue(med4)

        // 1st, 2nd, 3rd should be medium
        assertEquals(1L, scheduler.dequeue()!!.packet.header.messageId.leastSignificantBits)
        assertEquals(2L, scheduler.dequeue()!!.packet.header.messageId.leastSignificantBits)
        assertEquals(3L, scheduler.dequeue()!!.packet.header.messageId.leastSignificantBits)

        // 4th should be the LOW packet because maxMediumBurst (3) was reached!
        val fourth = scheduler.dequeue()!!
        assertEquals(PacketPriority.LOW, fourth.priority)
        assertEquals(100L, fourth.packet.header.messageId.leastSignificantBits)

        // 5th should be remaining medium
        assertEquals(4L, scheduler.dequeue()!!.packet.header.messageId.leastSignificantBits)
    }

    @Test
    fun testCancelIfPurgesMatchingPackets() {
        val med1 = createPacket(PacketPriority.MEDIUM, 1L)
        val med2 = createPacket(PacketPriority.MEDIUM, 2L)
        val high1 = createPacket(PacketPriority.HIGH, 3L)

        scheduler.enqueue(med1)
        scheduler.enqueue(med2)
        scheduler.enqueue(high1)

        val cancelledCount = scheduler.cancelIf { it.packet.header.messageId.leastSignificantBits == 2L }
        assertEquals(1, cancelledCount)

        // Remaining should be high1, then med1
        assertEquals(3L, scheduler.dequeue()!!.packet.header.messageId.leastSignificantBits)
        assertEquals(1L, scheduler.dequeue()!!.packet.header.messageId.leastSignificantBits)
        assertEquals(null, scheduler.dequeue())
    }

    @Test
    fun testWorkerLoopDispatching() = runBlocking {
        val testScheduler = PriorityPacketScheduler(packetPacingMs = 0L)
        val sentPackets = mutableListOf<Long>()

        testScheduler.enqueue(createPacket(PacketPriority.HIGH, 1L))
        testScheduler.enqueue(createPacket(PacketPriority.MEDIUM, 2L))

        testScheduler.start(this) { scheduledItem ->
            sentPackets.add(scheduledItem.packet.header.messageId.leastSignificantBits)
            true
        }

        var waited = 0
        while (testScheduler.totalSent < 2L && waited < 1000) {
            delay(15)
            waited += 15
        }

        testScheduler.stop()

        assertEquals(2, sentPackets.size)
        assertEquals(1L, sentPackets[0])
        assertEquals(2L, sentPackets[1])
        assertEquals(2L, testScheduler.totalSent)
    }
}
