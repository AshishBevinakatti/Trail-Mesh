package com.example.mini_project.domain.model

data class Peer(
    val peerId: String,
    val displayName: String,
    val trekId: String? = null,
    val connectionState: ConnectionState = ConnectionState.DISCONNECTED,
    val lastSeen: Long = System.currentTimeMillis(),
    val rssi: Int = 0,
    val batteryLevel: Int? = null,
    val capabilities: List<String> = listOf("TEXT", "IMAGE", "SOS", "RELAY"),
    val protocolVersion: Int = 1,
    val bluetoothAddress: String? = null,
    /** Runtime-only GPS position shared by this peer; never persisted. */
    val location: SharedLocation? = null
) {
    val proximity: ProximityLevel
        get() = ProximityLevel.fromRssi(rssi)

    val isDirectlyConnected: Boolean
        get() = connectionState == ConnectionState.CONNECTED

    val isAlive: Boolean
        get() = (System.currentTimeMillis() - lastSeen) < 30_000L // 30 second timeout
}
