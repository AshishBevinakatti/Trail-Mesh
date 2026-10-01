package com.example.mini_project.ble.advertiser

import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets

data class BeaconPayload(
    val version: Int = 1,
    val nodeId: String,         // e.g. "TM-A4F1" or 6-8 chars
    val trekIdHash: Int = 0,    // CRC-32 / hashCode of Trek ID
    val isSosActive: Boolean = false,
    val batteryLevel: Int = 100 // 0-100%
) {
    fun toByteArray(): ByteArray {
        val buffer = ByteBuffer.allocate(13)
        buffer.put(version.toByte())

        // 6 bytes for truncated Node ID (padded with spaces if shorter)
        val nodeBytes = nodeId.toByteArray(StandardCharsets.UTF_8).take(6).toByteArray()
        val paddedNodeBytes = ByteArray(6) { ' '.code.toByte() }
        System.arraycopy(nodeBytes, 0, paddedNodeBytes, 0, nodeBytes.size)
        buffer.put(paddedNodeBytes)

        // 4 bytes Trek ID Hash
        buffer.putInt(trekIdHash)

        // 1 byte flags: bit 0 = SOS
        val flags = if (isSosActive) 0x01.toByte() else 0x00.toByte()
        buffer.put(flags)

        // 1 byte battery level
        buffer.put(batteryLevel.coerceIn(0, 100).toByte())

        return buffer.array()
    }

    companion object {
        fun fromByteArray(bytes: ByteArray): BeaconPayload? {
            if (bytes.size < 13) return null
            val buffer = ByteBuffer.wrap(bytes)
            val version = buffer.get().toInt() and 0xFF

            val nodeBytes = ByteArray(6)
            buffer.get(nodeBytes)
            val nodeId = String(nodeBytes, StandardCharsets.UTF_8).trim()

            val trekHash = buffer.getInt()
            val flags = buffer.get().toInt()
            val isSos = (flags and 0x01) != 0
            val battery = buffer.get().toInt() and 0xFF

            return BeaconPayload(
                version = version,
                nodeId = nodeId,
                trekIdHash = trekHash,
                isSosActive = isSos,
                batteryLevel = battery
            )
        }

        fun computeTrekHash(trekId: String?): Int {
            return trekId?.hashCode() ?: 0
        }
    }
}
