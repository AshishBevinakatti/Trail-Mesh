package com.example.mini_project.ble.gatt

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.content.Context
import android.os.Build
import android.util.Log
import com.example.mini_project.ble.BleConstants
import com.example.mini_project.ble.protocol.MeshPacket
import com.example.mini_project.ble.protocol.PacketSerializer
import com.example.mini_project.ui.screens.permissions.PermissionUtils
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap

class GattClientManager(
    private val context: Context,
    private val bluetoothAdapter: BluetoothAdapter?,
    private val onPacketReceived: (MeshPacket, BluetoothDevice) -> Unit,
    private val onConnectionStateChanged: (String, Boolean) -> Unit
) {
    companion object {
        private const val TAG = "GattClientManager"
    }

    private val activeConnections = ConcurrentHashMap<String, BluetoothGatt>()
    private val pendingWrites = ConcurrentHashMap<String, (Boolean) -> Unit>()
    private val queuedPackets = ConcurrentHashMap<String, MutableList<Pair<MeshPacket, (Boolean) -> Unit>>>()

    private val gattCallback = object : BluetoothGattCallback() {

        @SuppressLint("MissingPermission")
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            super.onConnectionStateChange(gatt, status, newState)
            val address = gatt.device.address
            if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                Log.d(TAG, "[GATT_CLI] Connected to peripheral $address. Requesting MTU 512...")
                activeConnections[address] = gatt

                // Request high MTU for chunked image transfers & efficient messaging
                val mtuRequested = gatt.requestMtu(BleConstants.DEFAULT_MTU)
                if (!mtuRequested) {
                    gatt.discoverServices()
                }
                onConnectionStateChanged(address, true)
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED || status != BluetoothGatt.GATT_SUCCESS) {
                Log.d(TAG, "[GATT_CLI] Disconnected from peripheral $address (status=$status)")
                activeConnections.remove(address)?.close()
                pendingWrites.remove(address)?.invoke(false)
                queuedPackets.remove(address)?.forEach { it.second(false) }
                onConnectionStateChanged(address, false)
            }
        }

        @SuppressLint("MissingPermission")
        override fun onMtuChanged(gatt: BluetoothGatt, mtu: Int, status: Int) {
            super.onMtuChanged(gatt, mtu, status)
            Log.d(TAG, "[GATT_CLI] Negotiated MTU=$mtu with ${gatt.device.address}. Discovering services...")
            gatt.discoverServices()
        }

        @SuppressLint("MissingPermission")
        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            super.onServicesDiscovered(gatt, status)
            val address = gatt.device.address
            if (status == BluetoothGatt.GATT_SUCCESS) {
                val service = gatt.getService(BleConstants.TRAILMESH_SERVICE_UUID)
                if (service != null) {
                    Log.d(TAG, "[GATT_CLI] Discovered TrailMesh service on $address")
                    // Enable notifications on TX characteristic
                    val txChar = service.getCharacteristic(BleConstants.CHAR_TX_UUID)
                    if (txChar != null) {
                        gatt.setCharacteristicNotification(txChar, true)
                        val descriptor = txChar.getDescriptor(BleConstants.CLIENT_CONFIG_DESCRIPTOR_UUID)
                        if (descriptor != null) {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                gatt.writeDescriptor(descriptor, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
                            } else {
                                @Suppress("DEPRECATION")
                                descriptor.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                                @Suppress("DEPRECATION")
                                gatt.writeDescriptor(descriptor)
                            }
                        }
                    }
                    flushQueuedPackets(address)
                } else {
                    Log.w(TAG, "[GATT_CLI] TrailMesh service not found on $address")
                }
            } else {
                Log.e(TAG, "[GATT_CLI] Service discovery failed on $address: $status")
            }
        }

        @Deprecated("Deprecated in Java")
        override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
            super.onCharacteristicChanged(gatt, characteristic)
            handleNotificationBytes(gatt.device, characteristic.value)
        }

        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray
        ) {
            super.onCharacteristicChanged(gatt, characteristic, value)
            handleNotificationBytes(gatt.device, value)
        }

        private fun handleNotificationBytes(device: BluetoothDevice, value: ByteArray?) {
            if (value == null) return
            val packet = PacketSerializer.deserialize(value)
            if (packet != null) {
                Log.d(TAG, "[GATT_CLI] Received packet via notification from ${device.address}: type=${packet.header.type}")
                onPacketReceived(packet, device)
            }
        }

        override fun onCharacteristicWrite(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, status: Int) {
            super.onCharacteristicWrite(gatt, characteristic, status)
            val address = gatt.device.address
            val success = (status == BluetoothGatt.GATT_SUCCESS)
            Log.d(TAG, "[GATT_CLI] Characteristic write completed on $address: success=$success")
            pendingWrites.remove(address)?.invoke(success)
            flushQueuedPackets(address)
        }
    }

    @SuppressLint("MissingPermission")
    fun connectToPeer(deviceAddress: String): Boolean {
        if (!PermissionUtils.hasAllRequiredPermissions(context)) {
            Log.w(TAG, "[GATT_CLI] Missing Bluetooth permissions to connect")
            return false
        }

        val device = bluetoothAdapter?.getRemoteDevice(deviceAddress) ?: return false
        if (activeConnections.containsKey(deviceAddress)) {
            Log.d(TAG, "[GATT_CLI] Already connected to $deviceAddress")
            return true
        }

        try {
            val gatt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                device.connectGatt(context, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
            } else {
                device.connectGatt(context, false, gattCallback)
            }
            if (gatt != null) {
                activeConnections[deviceAddress] = gatt
                return true
            }
        } catch (e: Exception) {
            Log.e(TAG, "[GATT_CLI] Exception connecting to $deviceAddress: ${e.message}")
        }
        return false
    }

    @SuppressLint("MissingPermission")
    fun sendPacket(targetAddress: String, packet: MeshPacket, onComplete: (Boolean) -> Unit) {
        if (!PermissionUtils.hasAllRequiredPermissions(context)) {
            onComplete(false)
            return
        }

        synchronized(queuedPackets) {
            val gatt = activeConnections[targetAddress]
            val service = gatt?.getService(BleConstants.TRAILMESH_SERVICE_UUID)
            val rxChar = service?.getCharacteristic(BleConstants.CHAR_RX_UUID)

            // If not connected, or services not ready, or a write is currently in-flight
            if (gatt == null || rxChar == null || pendingWrites.containsKey(targetAddress)) {
                Log.d(TAG, "[GATT_CLI] Queuing packet for $targetAddress (connected=${gatt != null}, rxReady=${rxChar != null}, writePending=${pendingWrites.containsKey(targetAddress)})")
                val queue = queuedPackets.getOrPut(targetAddress) { mutableListOf() }
                queue.add(Pair(packet, onComplete))

                if (gatt == null) {
                    val connecting = connectToPeer(targetAddress)
                    if (!connecting) {
                        Log.e(TAG, "[GATT_CLI] Failed to initiate connection to $targetAddress")
                        queue.remove(Pair(packet, onComplete))
                        onComplete(false)
                    }
                }
                return
            }

            sendPacketInternal(targetAddress, gatt, rxChar, packet, onComplete)
        }
    }

    @SuppressLint("MissingPermission")
    private fun sendPacketInternal(
        targetAddress: String,
        gatt: BluetoothGatt,
        rxChar: BluetoothGattCharacteristic,
        packet: MeshPacket,
        onComplete: (Boolean) -> Unit
    ) {
        val rawBytes = PacketSerializer.serialize(packet)
        pendingWrites[targetAddress] = onComplete

        try {
            val initiated = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val result = gatt.writeCharacteristic(rxChar, rawBytes, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT)
                result == BluetoothStatusCodes.SUCCESS
            } else {
                @Suppress("DEPRECATION")
                rxChar.value = rawBytes
                @Suppress("DEPRECATION")
                rxChar.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                @Suppress("DEPRECATION")
                gatt.writeCharacteristic(rxChar)
            }

            if (!initiated) {
                Log.e(TAG, "[GATT_CLI] Failed to initiate writeCharacteristic to $targetAddress")
                pendingWrites.remove(targetAddress)
                onComplete(false)
                flushQueuedPackets(targetAddress)
            }
        } catch (e: Exception) {
            Log.e(TAG, "[GATT_CLI] Exception writing packet to $targetAddress: ${e.message}")
            pendingWrites.remove(targetAddress)
            onComplete(false)
            flushQueuedPackets(targetAddress)
        }
    }

    private fun flushQueuedPackets(targetAddress: String) {
        synchronized(queuedPackets) {
            if (pendingWrites.containsKey(targetAddress)) {
                return
            }
            val list = queuedPackets[targetAddress] ?: return
            if (list.isEmpty()) {
                queuedPackets.remove(targetAddress)
                return
            }
            val gatt = activeConnections[targetAddress]
            if (gatt == null) return
            val service = gatt.getService(BleConstants.TRAILMESH_SERVICE_UUID) ?: return
            val rxChar = service.getCharacteristic(BleConstants.CHAR_RX_UUID) ?: return

            val next = list.removeAt(0)
            if (list.isEmpty()) {
                queuedPackets.remove(targetAddress)
            }
            sendPacketInternal(targetAddress, gatt, rxChar, next.first, next.second)
        }
    }

    @SuppressLint("MissingPermission")
    fun disconnectPeer(deviceAddress: String) {
        pendingWrites.remove(deviceAddress)?.invoke(false)
        synchronized(queuedPackets) {
            queuedPackets.remove(deviceAddress)?.forEach { it.second(false) }
        }
        val gatt = activeConnections.remove(deviceAddress)
        if (gatt != null) {
            try {
                if (PermissionUtils.hasAllRequiredPermissions(context)) {
                    gatt.disconnect()
                    gatt.close()
                }
            } catch (e: Exception) {
                Log.e(TAG, "[GATT_CLI] Error disconnecting $deviceAddress: ${e.message}")
            }
        }
    }

    fun isConnected(deviceAddress: String): Boolean {
        return activeConnections.containsKey(deviceAddress)
    }

    fun getConnectedAddresses(): Set<String> {
        return activeConnections.keys.toSet()
    }

    @SuppressLint("MissingPermission")
    fun disconnectAll() {
        pendingWrites.values.forEach { it(false) }
        pendingWrites.clear()
        synchronized(queuedPackets) {
            queuedPackets.values.forEach { list -> list.forEach { it.second(false) } }
            queuedPackets.clear()
        }
        activeConnections.forEach { (_, gatt) ->
            try {
                if (PermissionUtils.hasAllRequiredPermissions(context)) {
                    gatt.disconnect()
                    gatt.close()
                }
            } catch (e: Exception) {
                // Ignore
            }
        }
        activeConnections.clear()
    }
}
