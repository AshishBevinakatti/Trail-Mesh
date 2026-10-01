package com.example.mini_project.ble.scanner

import com.example.mini_project.ble.advertiser.BeaconPayload

data class DiscoveredBeacon(
    val deviceAddress: String,
    val deviceName: String?,
    val rssi: Int,
    val payload: BeaconPayload,
    val timestamp: Long = System.currentTimeMillis()
)
