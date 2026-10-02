package com.example.mini_project.ble.gatt

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothGattServer
import android.bluetooth.BluetoothGattServerCallback
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.content.Context
import android.os.Build
import android.util.Log
import com.example.mini_project.ble.BleConstants
import com.example.mini_project.ble.protocol.MeshPacket
import com.example.mini_project.ble.protocol.PacketSerializer
import com.example.mini_project.ui.screens.permissions.PermissionUtils
import java.util.concurrent.ConcurrentHashMap

class GattServerManager(
    private val context: Context,
    private val onPacketReceived: (MeshPacket, BluetoothDevice) -> Unit,
    private val onClientConnectionChanged: (BluetoothDevice, Boolean) -> Unit
) {
    companion object {
        private const val TAG = "GattServerManager"
    }

    private var gattServer: BluetoothGattServer? = null
    private val connectedClients = ConcurrentHashMap<String, BluetoothDevice>()
    // MACs that completed CCCD write (TX notifications actually enabled).
    // notifyCharacteristicChanged returns SUCCESS even when CCCD is off on some
    // stacks, but the peer never receives bytes -> track readiness explicitly.
    private val notifyReadyClients = ConcurrentHashMap<String, Boolean>()

    private val gattServerCallback = object : BluetoothGattServerCallback() {

        override fun onConnectionStateChange(device: BluetoothDevice, status: Int, newState: Int) {
            super.onConnectionStateChange(device, status, newState)
            val address = device.address
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                Log.d(TAG, "[GATT_SRV] Remote client connected: $address (awaiting CCCD for notify)")
                connectedClients[address] = device
                onClientConnectionChanged(device, true)
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                Log.d(TAG, "[GATT_SRV] Remote client disconnected: $address")
                connectedClients.remove(address)
                notifyReadyClients.remove(address)
                onClientConnectionChanged(device, false)
            }
        }

        @SuppressLint("MissingPermission")
        override fun onCharacteristicWriteRequest(
            device: BluetoothDevice,
            requestId: Int,
            characteristic: BluetoothGattCharacteristic,
            preparedWrite: Boolean,
            responseNeeded: Boolean,
            offset: Int,
            value: ByteArray?
        ) {
            super.onCharacteristicWriteRequest(device, requestId, characteristic, preparedWrite, responseNeeded, offset, value)

            if (responseNeeded) {
                try {
                    gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, value)
                } catch (e: Exception) {
                    Log.e(TAG, "[GATT_SRV] Error sending write response: ${e.message}")
                }
            }

            if (characteristic.uuid == BleConstants.CHAR_RX_UUID && value != null) {
                val packet = PacketSerializer.deserialize(value)
                if (packet != null) {
                    Log.d(TAG, "[GATT_SRV] Valid packet received from ${device.address}: type=${packet.header.type}, id=${packet.header.messageId}")
                    onPacketReceived(packet, device)
                } else {
                    Log.w(TAG, "[GATT_SRV] Received corrupted or invalid packet bytes (${value.size} bytes)")
                }
            }
        }

        @SuppressLint("MissingPermission")
        override fun onDescriptorWriteRequest(
            device: BluetoothDevice,
            requestId: Int,
            descriptor: BluetoothGattDescriptor,
            preparedWrite: Boolean,
            responseNeeded: Boolean,
            offset: Int,
            value: ByteArray?
        ) {
            super.onDescriptorWriteRequest(device, requestId, descriptor, preparedWrite, responseNeeded, offset, value)
            if (responseNeeded) {
                try {
                    gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, value)
                } catch (e: Exception) {
                    Log.e(TAG, "[GATT_SRV] Error sending descriptor response: ${e.message}")
                }
            }
            if (descriptor.uuid == BleConstants.CLIENT_CONFIG_DESCRIPTOR_UUID) {
                notifyReadyClients[device.address] = true
                Log.d(TAG, "[GATT_SRV] CCCD enabled by ${device.address} -> TX notify ready")
            } else {
                Log.d(TAG, "[GATT_SRV] Descriptor write accepted from ${device.address}")
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun start(): Boolean {
        if (!PermissionUtils.hasAllRequiredPermissions(context)) {
            Log.w(TAG, "[GATT_SRV] Missing Bluetooth permissions to open GATT server")
            return false
        }

        val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        if (bluetoothManager == null) {
            Log.e(TAG, "[GATT_SRV] BluetoothManager is unavailable")
            return false
        }

        try {
            gattServer = bluetoothManager.openGattServer(context, gattServerCallback)
            if (gattServer == null) {
                Log.e(TAG, "[GATT_SRV] openGattServer returned null")
                return false
            }

            // Create Primary TrailMesh Service
            val service = BluetoothGattService(
                BleConstants.TRAILMESH_SERVICE_UUID,
                BluetoothGattService.SERVICE_TYPE_PRIMARY
            )

            // RX Characteristic (Inbound writes)
            val rxChar = BluetoothGattCharacteristic(
                BleConstants.CHAR_RX_UUID,
                BluetoothGattCharacteristic.PROPERTY_WRITE or BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE,
                BluetoothGattCharacteristic.PERMISSION_WRITE
            )

            // TX Characteristic (Outbound notifications)
            val txChar = BluetoothGattCharacteristic(
                BleConstants.CHAR_TX_UUID,
                BluetoothGattCharacteristic.PROPERTY_NOTIFY or BluetoothGattCharacteristic.PROPERTY_READ,
                BluetoothGattCharacteristic.PERMISSION_READ
            )

            val cccdDescriptor = BluetoothGattDescriptor(
                BleConstants.CLIENT_CONFIG_DESCRIPTOR_UUID,
                BluetoothGattDescriptor.PERMISSION_READ or BluetoothGattDescriptor.PERMISSION_WRITE
            )
            txChar.addDescriptor(cccdDescriptor)

            service.addCharacteristic(rxChar)
            service.addCharacteristic(txChar)

            gattServer?.addService(service)
            Log.d(TAG, "[GATT_SRV] TrailMesh GATT service registered successfully")
            return true
        } catch (e: Exception) {
            Log.e(TAG, "[GATT_SRV] Exception while opening GATT server: ${e.message}", e)
            return false
        }
    }

    @SuppressLint("MissingPermission")
    fun sendPacket(clientAddress: String, packet: MeshPacket): Boolean {
        if (!PermissionUtils.hasAllRequiredPermissions(context)) {
            Log.w(TAG, "[GATT_SRV] Missing permissions to notify client")
            return false
        }

        val device = connectedClients[clientAddress] ?: return false
        val server = gattServer ?: return false
        val service = server.getService(BleConstants.TRAILMESH_SERVICE_UUID) ?: return false
        val txChar = service.getCharacteristic(BleConstants.CHAR_TX_UUID) ?: return false

        val rawBytes = PacketSerializer.serialize(packet)
        if (notifyReadyClients[clientAddress] != true) {
            Log.w(TAG, "[GATT_SRV] Notify to $clientAddress without CCCD enabled (${rawBytes.size}B) - peer may not receive")
        } else {
            Log.d(TAG, "[GATT_SRV] Notify ${rawBytes.size}B type=${packet.header.type} id=${packet.header.messageId} to $clientAddress")
        }
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val status = server.notifyCharacteristicChanged(device, txChar, false, rawBytes)
                val ok = status == BluetoothStatusCodes.SUCCESS
                if (!ok) Log.w(TAG, "[GATT_SRV] notifyCharacteristicChanged failed status=$status to $clientAddress")
                ok
            } else {
                @Suppress("DEPRECATION")
                txChar.value = rawBytes
                @Suppress("DEPRECATION")
                server.notifyCharacteristicChanged(device, txChar, false)
            }
        } catch (e: Exception) {
            Log.e(TAG, "[GATT_SRV] Error sending packet notification to $clientAddress: ${e.message}")
            false
        }
    }

    fun isClientConnected(clientAddress: String): Boolean {
        return connectedClients.containsKey(clientAddress)
    }

    fun isNotificationReady(clientAddress: String): Boolean {
        return connectedClients.containsKey(clientAddress) && notifyReadyClients[clientAddress] == true
    }

    fun getConnectedClients(): Set<String> {
        return connectedClients.keys.toSet()
    }

    @SuppressLint("MissingPermission")
    fun stop() {
        try {
            if (PermissionUtils.hasAllRequiredPermissions(context)) {
                gattServer?.close()
            }
        } catch (e: Exception) {
            Log.e(TAG, "[GATT_SRV] Exception closing GATT server: ${e.message}")
        }
        gattServer = null
        connectedClients.clear()
        notifyReadyClients.clear()
        Log.d(TAG, "[GATT_SRV] GATT server closed")
    }
}
