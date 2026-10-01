package com.example.mini_project.ble

import android.os.ParcelUuid
import java.util.UUID

object BleConstants {
    // 128-bit Base Service UUID for TrailMesh (0x544D = ASCII 'T','M')
    val TRAILMESH_SERVICE_UUID: UUID = UUID.fromString("0000544D-0000-1000-8000-00805F9B34FB")
    val TRAILMESH_PARCEL_UUID = ParcelUuid(TRAILMESH_SERVICE_UUID)

    // GATT Characteristics:
    // RX Characteristic: Client writes data here to send to server
    val CHAR_RX_UUID: UUID = UUID.fromString("0000544E-0000-1000-8000-00805F9B34FB")

    // TX Characteristic: Server notifies client of incoming data
    val CHAR_TX_UUID: UUID = UUID.fromString("0000544F-0000-1000-8000-00805F9B34FB")

    // Client Characteristic Configuration Descriptor (CCCD) for notifications
    val CLIENT_CONFIG_DESCRIPTOR_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805F9B34FB")

    // Manufacturer ID for custom manufacturer data (0x544D = 'T','M')
    const val MANUFACTURER_ID = 0x544D

    // Protocol constants
    const val PROTOCOL_VERSION = 1
    const val DEFAULT_MTU = 512
    const val MIN_MTU = 23
}
