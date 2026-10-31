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
import android.os.Handler
import android.os.Looper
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
        private const val CONNECT_TIMEOUT_MS = 12_000L
        private const val DISCOVERY_TIMEOUT_MS = 15_000L
        private const val DISCOVERY_FALLBACK_MS = 1_500L
        private const val WRITE_TIMEOUT_MS = 10_000L
        private const val CCCD_RETRY_DELAY_MS = 4_000L
        private const val MAX_CCCD_RETRIES = 1
    }

    private val activeConnections = ConcurrentHashMap<String, BluetoothGatt>()
    private val pendingWrites = ConcurrentHashMap<String, (Boolean) -> Unit>()
    private val queuedPackets = ConcurrentHashMap<String, MutableList<Pair<MeshPacket, (Boolean) -> Unit>>>()
    // True only after TrailMesh service + RX characteristic found (post MTU + discovery).
    private val servicesReady = ConcurrentHashMap<String, Boolean>()
    private val mtuByAddress = ConcurrentHashMap<String, Int>()
    private val connectingAddresses = Collections.synchronizedSet(mutableSetOf<String>())
    private val connectingGatts = ConcurrentHashMap<String, BluetoothGatt>()

    private val handler = Handler(Looper.getMainLooper())
    private val connectTimeouts = ConcurrentHashMap<String, Runnable>()
    private val discoveryTimeouts = ConcurrentHashMap<String, Runnable>()
    private val writeTimeouts = ConcurrentHashMap<String, Runnable>()
    private val readinessTimeouts = ConcurrentHashMap<String, Runnable>()
    private val pendingCccdAddresses = ConcurrentHashMap.newKeySet<String>()
    private val cccdRetryAttempts = ConcurrentHashMap<String, Int>()

    private val gattCallback = object : BluetoothGattCallback() {

        @SuppressLint("MissingPermission")
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            super.onConnectionStateChange(gatt, status, newState)
            val address = gatt.device.address
            if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                Log.d(TAG, "[GATT_CLI] Connected to peripheral $address. Requesting MTU 512...")
                cancelTimeout(connectTimeouts, address)
                connectingGatts.remove(address)
                activeConnections[address] = gatt
                connectingAddresses.remove(address)

                // Service discovery must never depend solely on onMtuChanged:
                // some stacks skip that callback, which used to leave the link
                // "connected but not ready" forever and queue every image chunk.
                scheduleTimeout(discoveryTimeouts, address, DISCOVERY_TIMEOUT_MS) {
                    if (activeConnections[address] === gatt && servicesReady[address] != true) {
                        Log.e(TAG, "[GATT_CLI] Service discovery timed out on $address")
                        failLink(address, "Service discovery timed out")
                    }
                }
                handler.postDelayed({
                    if (activeConnections[address] === gatt && servicesReady[address] != true) {
                        Log.d(TAG, "[GATT_CLI] Discovery fallback for $address (MTU callback not required)")
                        try { gatt.discoverServices() } catch (e: Exception) {
                            Log.e(TAG, "[GATT_CLI] Discovery fallback failed: ${e.message}")
                        }
                    }
                }, DISCOVERY_FALLBACK_MS)

                // Request high MTU for chunked image transfers & efficient messaging
                val mtuRequested = try { gatt.requestMtu(BleConstants.DEFAULT_MTU) } catch (e: Exception) { false }
                if (!mtuRequested) {
                    Log.w(TAG, "[GATT_CLI] requestMtu failed on $address, discovering with default MTU 23")
                    mtuByAddress[address] = BleConstants.MIN_MTU
                    try { gatt.discoverServices() } catch (e: Exception) { Log.e(TAG, "[GATT_CLI] discoverServices failed: ${e.message}") }
                }
                onConnectionStateChanged(address, true)
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED || status != BluetoothGatt.GATT_SUCCESS) {
                Log.d(TAG, "[GATT_CLI] Disconnected from peripheral $address (status=$status)")
                cancelAllTimeouts(address)
                pendingCccdAddresses.remove(address)
                cccdRetryAttempts.remove(address)
                connectingAddresses.remove(address)
                connectingGatts.remove(address)?.close()
                servicesReady.remove(address)
                mtuByAddress.remove(address)
                activeConnections.remove(address)?.close()
                pendingWrites.remove(address)?.invoke(false)
                queuedPackets.remove(address)?.forEach { it.second(false) }
                onConnectionStateChanged(address, false)
            }
        }

        @SuppressLint("MissingPermission")
        override fun onMtuChanged(gatt: BluetoothGatt, mtu: Int, status: Int) {
            super.onMtuChanged(gatt, mtu, status)
            val address = gatt.device.address
            if (activeConnections[address] !== gatt) return
            if (status == BluetoothGatt.GATT_SUCCESS) {
                mtuByAddress[address] = mtu
                Log.d(TAG, "[GATT_CLI] Negotiated MTU=$mtu with $address. Discovering services...")
            } else {
                mtuByAddress[address] = BleConstants.MIN_MTU
                Log.w(TAG, "[GATT_CLI] MTU negotiation failed on $address status=$status, using MTU 23")
            }
            if (servicesReady[address] != true) {
                try { gatt.discoverServices() } catch (e: Exception) { Log.e(TAG, "[GATT_CLI] discoverServices failed: ${e.message}") }
            }
        }

        @SuppressLint("MissingPermission")
        override fun onDescriptorWrite(gatt: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
            super.onDescriptorWrite(gatt, descriptor, status)
            val address = gatt.device.address
            Log.d(TAG, "[GATT_CLI] CCCD write on $address: status=$status (notifications ${if (status == BluetoothGatt.GATT_SUCCESS) "enabled" else "FAILED"})")
            // GATT allows only one outstanding operation. Mark the link ready
            // for RX writes only after this descriptor write finishes, otherwise
            // the first queued character write can be rejected.
            if (!pendingCccdAddresses.contains(address) || activeConnections[address] !== gatt) {
                return
            }

            if (status == BluetoothGatt.GATT_SUCCESS) {
                pendingCccdAddresses.remove(address)
                cccdRetryAttempts.remove(address)
                cancelTimeout(readinessTimeouts, address)
                markServiceReady(address)
                return
            }

            // Notification enable is best-effort but critical for ACK delivery:
            // without TX notifications this side can send but never hear ACKs.
            // A transient descriptor failure (busy stack, just-connected peer)
            // is retried once before falling back to RX-only readiness.
            val attempt = (cccdRetryAttempts[address] ?: 0) + 1
            if (attempt <= MAX_CCCD_RETRIES) {
                cccdRetryAttempts[address] = attempt
                Log.w(TAG, "[GATT_CLI] CCCD write failed on $address, retry $attempt/$MAX_CCCD_RETRIES in ${CCCD_RETRY_DELAY_MS}ms")
                handler.postDelayed({
                    if (!pendingCccdAddresses.contains(address) || activeConnections[address] !== gatt) return@postDelayed
                    val txChar = try {
                        gatt.getService(BleConstants.TRAILMESH_SERVICE_UUID)
                            ?.getCharacteristic(BleConstants.CHAR_TX_UUID)
                    } catch (e: Exception) { null }
                    val retryDescriptor = txChar?.getDescriptor(BleConstants.CLIENT_CONFIG_DESCRIPTOR_UUID)
                    if (txChar == null || retryDescriptor == null) {
                        Log.e(TAG, "[GATT_CLI] Cannot retry CCCD on $address: characteristic/descriptor missing")
                        pendingCccdAddresses.remove(address)
                        cccdRetryAttempts.remove(address)
                        cancelTimeout(readinessTimeouts, address)
                        markServiceReady(address)
                        return@postDelayed
                    }
                    Log.d(TAG, "[GATT_CLI] Retrying CCCD enable on $address")
                    val initiated = enableNotifications(gatt, txChar, retryDescriptor)
                    if (!initiated) {
                        Log.e(TAG, "[GATT_CLI] CCCD retry could not be initiated on $address")
                        pendingCccdAddresses.remove(address)
                        cccdRetryAttempts.remove(address)
                        cancelTimeout(readinessTimeouts, address)
                        markServiceReady(address)
                    }
                }, CCCD_RETRY_DELAY_MS)
            } else {
                Log.e(TAG, "[GATT_CLI] CCCD write failed on $address after $MAX_CCCD_RETRIES retries; RX-only mode")
                pendingCccdAddresses.remove(address)
                cccdRetryAttempts.remove(address)
                cancelTimeout(readinessTimeouts, address)
                markServiceReady(address)
            }
        }

        @SuppressLint("MissingPermission")
        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            super.onServicesDiscovered(gatt, status)
            val address = gatt.device.address
            if (activeConnections[address] !== gatt) return
            cancelTimeout(discoveryTimeouts, address)
            if (status == BluetoothGatt.GATT_SUCCESS) {
                val service = gatt.getService(BleConstants.TRAILMESH_SERVICE_UUID)
                if (service != null) {
                    Log.d(TAG, "[GATT_CLI] Discovered TrailMesh service on $address (MTU=${mtuByAddress[address] ?: 23})")
                    // Enable notifications on TX characteristic. RX writes stay
                    // queued until the CCCD operation finishes.
                    val txChar = service.getCharacteristic(BleConstants.CHAR_TX_UUID)
                    val descriptor = txChar?.getDescriptor(BleConstants.CLIENT_CONFIG_DESCRIPTOR_UUID)
                    if (txChar != null && descriptor != null) {
                        pendingCccdAddresses.add(address)
                        cccdRetryAttempts[address] = 0
                        val initiated = enableNotifications(gatt, txChar, descriptor)
                        if (initiated) {
                            // If the peer never answers the CCCD write (or gaTT
                            // queues the operation behind MTU exchange), still
                            // allow confirmed RX writes after a bounded grace.
                            // A retry may follow; markServiceReady is idempotent.
                            val readinessDelay =
                                CCCD_RETRY_DELAY_MS * (MAX_CCCD_RETRIES + 1) + 2_000L
                            scheduleTimeout(readinessTimeouts, address, readinessDelay) {
                                if (pendingCccdAddresses.remove(address)) {
                                    Log.w(TAG, "[GATT_CLI] CCCD write timed out on $address; enabling RX writes")
                                    cccdRetryAttempts.remove(address)
                                    markServiceReady(address)
                                }
                            }
                        } else {
                            pendingCccdAddresses.remove(address)
                            cccdRetryAttempts.remove(address)
                            markServiceReady(address)
                        }
                    } else {
                        markServiceReady(address)
                    }
                } else {
                    Log.w(TAG, "[GATT_CLI] TrailMesh service not found on $address")
                    failLink(address, "TrailMesh GATT service not found")
                }
            } else {
                Log.e(TAG, "[GATT_CLI] Service discovery failed on $address: $status")
                failLink(address, "Service discovery failed ($status)")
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
            cancelTimeout(writeTimeouts, address)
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

        if (!BluetoothAdapter.checkBluetoothAddress(deviceAddress)) {
            Log.w(TAG, "[GATT_CLI] Invalid Bluetooth address: $deviceAddress")
            return false
        }
        val device = try { bluetoothAdapter?.getRemoteDevice(deviceAddress) } catch (e: Exception) { null } ?: return false
        if (activeConnections.containsKey(deviceAddress)) {
            Log.d(
                TAG,
                "[GATT_CLI] Already connected to $deviceAddress " +
                    "(serviceReady=${servicesReady[deviceAddress] == true})"
            )
            return true
        }
        if (connectingAddresses.contains(deviceAddress)) {
            Log.d(TAG, "[GATT_CLI] Connection already in progress to $deviceAddress")
            return true
        }

        try {
            connectingAddresses.add(deviceAddress)
            val gatt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                device.connectGatt(context, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
            } else {
                device.connectGatt(context, false, gattCallback)
            }
            if (gatt != null) {
                // Published to activeConnections only on STATE_CONNECTED.
                connectingGatts[deviceAddress] = gatt
                scheduleTimeout(connectTimeouts, deviceAddress, CONNECT_TIMEOUT_MS) {
                    if (connectingAddresses.contains(deviceAddress)) {
                        Log.e(TAG, "[GATT_CLI] Connection timed out for $deviceAddress")
                        failLink(deviceAddress, "GATT connection timed out")
                    }
                }
                return true
            } else {
                connectingAddresses.remove(deviceAddress)
            }
        } catch (e: Exception) {
            connectingAddresses.remove(deviceAddress)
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
            val service = try { gatt?.getService(BleConstants.TRAILMESH_SERVICE_UUID) } catch (e: Exception) { null }
            val rxChar = try { service?.getCharacteristic(BleConstants.CHAR_RX_UUID) } catch (e: Exception) { null }

            // If not connected, or services/CCCD not ready, or a write is in-flight
            if (gatt == null || rxChar == null ||
                servicesReady[targetAddress] != true ||
                pendingWrites.containsKey(targetAddress)
            ) {
                val ready = servicesReady[targetAddress] == true
                Log.d(TAG, "[GATT_CLI] Queuing packet for $targetAddress (connected=${gatt != null}, svcReady=$ready, rxReady=${rxChar != null}, writePending=${pendingWrites.containsKey(targetAddress)}, queued=${queuedPackets[targetAddress]?.size ?: 0})")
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
        val mtu = mtuByAddress[targetAddress] ?: BleConstants.MIN_MTU
        if (rawBytes.size > mtu - 3) {
            Log.w(TAG, "[GATT_CLI] Packet ${rawBytes.size}B exceeds MTU $mtu on $targetAddress, relying on long-write fragmentation")
        } else {
            Log.d(TAG, "[GATT_CLI] Writing ${rawBytes.size}B type=${packet.header.type} id=${packet.header.messageId} to $targetAddress (MTU=$mtu)")
        }
        pendingWrites[targetAddress] = onComplete
        scheduleTimeout(writeTimeouts, targetAddress, WRITE_TIMEOUT_MS) {
            val pending = pendingWrites.remove(targetAddress)
            if (pending != null) {
                Log.e(TAG, "[GATT_CLI] Write timed out on $targetAddress (${rawBytes.size}B, MTU=$mtu)")
                pending(false)
                failLink(targetAddress, "GATT write timed out")
            }
        }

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
                cancelTimeout(writeTimeouts, targetAddress)
                pendingWrites.remove(targetAddress)
                onComplete(false)
                flushQueuedPackets(targetAddress)
            }
        } catch (e: Exception) {
            Log.e(TAG, "[GATT_CLI] Exception writing packet to $targetAddress: ${e.message}")
            cancelTimeout(writeTimeouts, targetAddress)
            pendingWrites.remove(targetAddress)
            onComplete(false)
            flushQueuedPackets(targetAddress)
        }
    }

    private fun flushQueuedPackets(targetAddress: String) {
        synchronized(queuedPackets) {
            if (servicesReady[targetAddress] != true ||
                pendingWrites.containsKey(targetAddress)
            ) {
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
    private fun enableNotifications(
        gatt: BluetoothGatt,
        txChar: BluetoothGattCharacteristic,
        descriptor: BluetoothGattDescriptor
    ): Boolean = try {
        val localEnabled = gatt.setCharacteristicNotification(txChar, true)
        if (!localEnabled) {
            Log.w(TAG, "[GATT_CLI] setCharacteristicNotification(false) on ${gatt.device.address}")
            false
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            gatt.writeDescriptor(
                descriptor,
                BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
            ) == BluetoothStatusCodes.SUCCESS
        } else {
            @Suppress("DEPRECATION")
            descriptor.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
            @Suppress("DEPRECATION")
            gatt.writeDescriptor(descriptor)
        }
    } catch (e: Exception) {
        Log.e(TAG, "[GATT_CLI] CCCD enable exception on ${gatt.device.address}: ${e.message}")
        false
    }

    private fun markServiceReady(deviceAddress: String) {
        if (activeConnections[deviceAddress] == null) return
        if (servicesReady[deviceAddress] == true) {
            flushQueuedPackets(deviceAddress)
            return
        }
        servicesReady[deviceAddress] = true
        Log.d(TAG, "[GATT_CLI] Link ready for RX writes: $deviceAddress")
        flushQueuedPackets(deviceAddress)
    }

    /** Tear down one link, fail every waiter exactly once, and notify listeners. */
    @SuppressLint("MissingPermission")
    private fun failLink(deviceAddress: String, reason: String) {
        Log.w(TAG, "[GATT_CLI] Failing link to $deviceAddress: $reason")
        cancelAllTimeouts(deviceAddress)
        pendingCccdAddresses.remove(deviceAddress)
        cccdRetryAttempts.remove(deviceAddress)
        connectingAddresses.remove(deviceAddress)
        connectingGatts.remove(deviceAddress)?.close()
        servicesReady.remove(deviceAddress)
        mtuByAddress.remove(deviceAddress)
        try { pendingWrites.remove(deviceAddress)?.invoke(false) } catch (e: Exception) {}
        synchronized(queuedPackets) {
            queuedPackets.remove(deviceAddress)?.forEach { try { it.second(false) } catch (e: Exception) {} }
        }
        val gatt = activeConnections.remove(deviceAddress)
        try {
            if (gatt != null && PermissionUtils.hasAllRequiredPermissions(context)) {
                gatt.disconnect()
                gatt.close()
            }
        } catch (e: Exception) {
            // Closing an already-dead GATT is expected.
        }
        onConnectionStateChanged(deviceAddress, false)
    }

    private fun scheduleTimeout(
        timeouts: ConcurrentHashMap<String, Runnable>,
        deviceAddress: String,
        delayMs: Long,
        action: () -> Unit
    ) {
        cancelTimeout(timeouts, deviceAddress)
        val runnable = Runnable {
            timeouts.remove(deviceAddress)
            action()
        }
        timeouts[deviceAddress] = runnable
        handler.postDelayed(runnable, delayMs)
    }

    private fun cancelTimeout(
        timeouts: ConcurrentHashMap<String, Runnable>,
        deviceAddress: String
    ) {
        timeouts.remove(deviceAddress)?.let { handler.removeCallbacks(it) }
    }

    private fun cancelAllTimeouts(deviceAddress: String) {
        cancelTimeout(connectTimeouts, deviceAddress)
        cancelTimeout(discoveryTimeouts, deviceAddress)
        cancelTimeout(writeTimeouts, deviceAddress)
        cancelTimeout(readinessTimeouts, deviceAddress)
    }

    @SuppressLint("MissingPermission")
    fun disconnectPeer(deviceAddress: String) {
        cancelAllTimeouts(deviceAddress)
        pendingCccdAddresses.remove(deviceAddress)
        cccdRetryAttempts.remove(deviceAddress)
        connectingAddresses.remove(deviceAddress)
        connectingGatts.remove(deviceAddress)?.close()
        servicesReady.remove(deviceAddress)
        mtuByAddress.remove(deviceAddress)
        try { pendingWrites.remove(deviceAddress)?.invoke(false) } catch (e: Exception) {}
        synchronized(queuedPackets) {
            queuedPackets.remove(deviceAddress)?.forEach { try { it.second(false) } catch (e: Exception) {} }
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

    fun isServiceReady(deviceAddress: String): Boolean {
        return activeConnections.containsKey(deviceAddress) && servicesReady[deviceAddress] == true
    }

    fun getMtu(deviceAddress: String): Int = mtuByAddress[deviceAddress] ?: BleConstants.MIN_MTU

    fun getConnectedAddresses(): Set<String> {
        return activeConnections.keys.toSet()
    }

    @SuppressLint("MissingPermission")
    fun disconnectAll() {
        handler.removeCallbacksAndMessages(null)
        connectTimeouts.clear()
        discoveryTimeouts.clear()
        writeTimeouts.clear()
        readinessTimeouts.clear()
        pendingCccdAddresses.clear()
        cccdRetryAttempts.clear()
        pendingWrites.values.forEach { try { it(false) } catch (e: Exception) {} }
        pendingWrites.clear()
        synchronized(queuedPackets) {
            queuedPackets.values.forEach { list -> list.forEach { try { it.second(false) } catch (e: Exception) {} } }
            queuedPackets.clear()
        }
        connectingAddresses.clear()
        connectingGatts.forEach { (_, gatt) ->
            try { gatt.close() } catch (e: Exception) { /* Ignore */ }
        }
        connectingGatts.clear()
        servicesReady.clear()
        mtuByAddress.clear()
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
