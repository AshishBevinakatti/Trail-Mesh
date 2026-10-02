package com.example.mini_project.ble

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.util.Log
import com.example.mini_project.ble.advertiser.BeaconPayload
import com.example.mini_project.ble.advertiser.BleAdvertiser
import com.example.mini_project.ble.gatt.GattClientManager
import com.example.mini_project.ble.gatt.GattServerManager
import com.example.mini_project.ble.protocol.MeshPacket
import com.example.mini_project.ble.scanner.BleScanner
import com.example.mini_project.ble.scanner.DiscoveredBeacon
import com.example.mini_project.ui.screens.permissions.PermissionUtils
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class BleManager(
    private val context: Context,
    private val onBeaconDiscovered: (DiscoveredBeacon) -> Unit,
    private val onPacketReceived: (MeshPacket, BluetoothDevice) -> Unit,
    private val onPeerConnectionChanged: (String, Boolean) -> Unit
) {
    companion object {
        private const val TAG = "BleManager"
    }

    private val bluetoothManager: BluetoothManager? =
        context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    val bluetoothAdapter: BluetoothAdapter? = bluetoothManager?.adapter

    private val _isBluetoothEnabled = MutableStateFlow(bluetoothAdapter?.isEnabled == true)
    val isBluetoothEnabled: StateFlow<Boolean> = _isBluetoothEnabled.asStateFlow()

    val advertiser = BleAdvertiser(context, bluetoothAdapter)
    val scanner = BleScanner(context, bluetoothAdapter, onBeaconDiscovered)

    val gattServer = GattServerManager(
        context = context,
        onPacketReceived = onPacketReceived,
        onClientConnectionChanged = { device, connected ->
            onPeerConnectionChanged(device.address, connected)
        }
    )

    val gattClient = GattClientManager(
        context = context,
        bluetoothAdapter = bluetoothAdapter,
        onPacketReceived = onPacketReceived,
        onConnectionStateChanged = onPeerConnectionChanged
    )

    val isAdvertising: StateFlow<Boolean> = advertiser.isAdvertising
    val isScanning: StateFlow<Boolean> = scanner.isScanning

    private var currentPayload: BeaconPayload? = null

    private val bluetoothReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == BluetoothAdapter.ACTION_STATE_CHANGED) {
                val state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)
                val enabled = (state == BluetoothAdapter.STATE_ON)
                _isBluetoothEnabled.value = enabled
                Log.d(TAG, "[BLE_MGR] Bluetooth state changed: enabled=$enabled")

                if (!enabled) {
                    stopMeshServices()
                } else {
                    currentPayload?.let { startMeshServices(it) }
                }
            }
        }
    }

    init {
        try {
            val filter = IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED)
            context.registerReceiver(bluetoothReceiver, filter)
        } catch (e: Exception) {
            Log.e(TAG, "[BLE_MGR] Could not register Bluetooth receiver: ${e.message}")
        }
    }

    fun refreshBluetoothState(): Boolean {
        val enabled = bluetoothAdapter?.isEnabled == true
        _isBluetoothEnabled.value = enabled
        return enabled
    }

    fun isBleSupported(): Boolean {
        return bluetoothAdapter != null && context.packageManager.hasSystemFeature(
            android.content.pm.PackageManager.FEATURE_BLUETOOTH_LE
        )
    }

    fun startMeshServices(payload: BeaconPayload): Boolean {
        currentPayload = payload

        if (!PermissionUtils.hasAllRequiredPermissions(context)) {
            Log.w(TAG, "[BLE_MGR] Missing permissions to start mesh services")
            return false
        }

        if (bluetoothAdapter == null || !bluetoothAdapter.isEnabled) {
            Log.w(TAG, "[BLE_MGR] Bluetooth adapter is off or unavailable")
            return false
        }

        // 1. Start hosting local GATT server
        gattServer.start()

        // 2. Start advertising our beacon and scanning for peers
        val advStarted = advertiser.startAdvertising(payload)
        val scanStarted = scanner.startScanning()

        Log.d(TAG, "[BLE_MGR] Mesh services started: adv=$advStarted, scan=$scanStarted")
        return advStarted || scanStarted
    }

    fun updateBeaconPayload(payload: BeaconPayload) {
        currentPayload = payload
        if (isAdvertising.value) {
            advertiser.stopAdvertising()
            advertiser.startAdvertising(payload)
        }
    }

    fun connectToPeer(deviceAddress: String): Boolean {
        return gattClient.connectToPeer(deviceAddress)
    }

    fun sendPacket(targetAddress: String, packet: MeshPacket, onComplete: (Boolean) -> Unit) {
        // If the peer is connected to our local GATT server, notify them via TX characteristic
        if (gattServer.isClientConnected(targetAddress)) {
            val sent = gattServer.sendPacket(targetAddress, packet)
            if (sent) {
                Log.d(TAG, "[BLE_MGR] Packet delivered via GATT server notification to $targetAddress")
                onComplete(true)
                return
            }
        }
        // Otherwise send via GATT client write (with automatic on-demand connection & queueing)
        gattClient.sendPacket(targetAddress, packet, onComplete)
    }

    fun broadcastPacket(packet: MeshPacket) {
        val targets = (gattServer.getConnectedClients() + gattClient.getConnectedAddresses()).toSet()
        targets.forEach { address ->
            sendPacket(address, packet) { success ->
                Log.d(TAG, "[BLE_MGR] Broadcast to $address: success=$success")
            }
        }
    }

    fun isPeerConnected(deviceAddress: String): Boolean {
        return gattClient.isConnected(deviceAddress) || gattServer.isClientConnected(deviceAddress)
    }

    fun stopMeshServices() {
        advertiser.stopAdvertising()
        scanner.stopScanning()
        gattServer.stop()
        gattClient.disconnectAll()
        Log.d(TAG, "[BLE_MGR] Mesh services stopped")
    }

    fun cleanup() {
        stopMeshServices()
        try {
            context.unregisterReceiver(bluetoothReceiver)
        } catch (e: Exception) {
            // Ignore unregister issues during teardown
        }
    }
}
