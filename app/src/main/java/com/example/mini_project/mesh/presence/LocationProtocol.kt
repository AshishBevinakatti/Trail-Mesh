package com.example.mini_project.mesh.presence

import com.example.mini_project.domain.model.SharedLocation
import java.nio.ByteBuffer

/**
 * Compact PEER_LOCATION payload.
 *
 * Layout (big endian):
 *   byte  version
 *   byte  flags (bit 0 = sharing)
 *   double latitude
 *   double longitude
 *   float accuracy metres
 *   long  GPS fix timestamp
 *
 * A sharing=false payload tells peers to forget the last position immediately.
 * The payload may be encrypted by the caller with the active trek key.
 */
object LocationProtocol {

    const val VERSION = 1
    const val PAYLOAD_SIZE = 30
    private const val FLAG_SHARING = 0x01

    fun encode(location: SharedLocation): ByteArray {
        val buffer = ByteBuffer.allocate(PAYLOAD_SIZE)
        buffer.put(VERSION.toByte())
        buffer.put(if (location.sharing) FLAG_SHARING.toByte() else 0.toByte())
        buffer.putDouble(location.latitude)
        buffer.putDouble(location.longitude)
        buffer.putFloat(location.accuracyMeters)
        buffer.putLong(location.timestamp)
        return buffer.array()
    }

    fun decode(payload: ByteArray): SharedLocation? {
        if (payload.size < PAYLOAD_SIZE) return null
        return try {
            val buffer = ByteBuffer.wrap(payload)
            val version = buffer.get().toInt() and 0xFF
            if (version != VERSION) return null
            val flags = buffer.get().toInt() and 0xFF
            val sharing = flags and FLAG_SHARING != 0
            val latitude = buffer.double
            val longitude = buffer.double
            val accuracy = buffer.float
            val timestamp = buffer.long
            if (timestamp <= 0L) return null

            if (!sharing) {
                return SharedLocation(
                    latitude = 0.0,
                    longitude = 0.0,
                    accuracyMeters = 0f,
                    timestamp = timestamp,
                    sharing = false
                )
            }

            SharedLocation(
                latitude = latitude,
                longitude = longitude,
                accuracyMeters = accuracy,
                timestamp = timestamp,
                sharing = true
            ).takeIf { it.isValid() }
        } catch (e: Exception) {
            null
        }
    }
}
