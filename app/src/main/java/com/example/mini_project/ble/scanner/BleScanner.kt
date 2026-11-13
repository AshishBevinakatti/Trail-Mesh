package com.example.mini_project.ble.scanner
import com.example.mini_project.resource.battery.BatteryOptimizer
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.util.Log
import com.example.mini_project.ble.BleConstants
import com.example.mini_project.ble.advertiser.BeaconPayload
import com.example.mini_project.ui.screens.permissions.PermissionUtils
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collectLatest


class BleScanner(
    private val context: Context,
    private val bluetoothAdapter: BluetoothAdapter?,
    private val batteryOptimizer: BatteryOptimizer,
    private val onBeaconDiscovered: (DiscoveredBeacon) -> Unit
){
    companion object {
        private const val TAG = "BleScanner"
    }

    private var scanner: BluetoothLeScanner? = null
    private val scannerScope =
    CoroutineScope(SupervisorJob() + Dispatchers.Main)

private var scanCycleJob: Job? = null

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult?) {
            super.onScanResult(callbackType, result)
            result?.let { processScanResult(it) }
        }

        override fun onBatchScanResults(results: MutableList<ScanResult>?) {
            super.onBatchScanResults(results)
            results?.forEach { processScanResult(it) }
        }

        override fun onScanFailed(errorCode: Int) {
            super.onScanFailed(errorCode)
            val errorMsg = when (errorCode) {
                SCAN_FAILED_ALREADY_STARTED -> "Scan already started"
                SCAN_FAILED_APPLICATION_REGISTRATION_FAILED -> "App registration failed"
                SCAN_FAILED_FEATURE_UNSUPPORTED -> "BLE scanning unsupported"
                SCAN_FAILED_INTERNAL_ERROR -> "BLE internal scanner error"
                SCAN_FAILED_OUT_OF_HARDWARE_RESOURCES -> "Out of BLE hardware resources"
                else -> "Scan failed with error $errorCode"
            }
            Log.e(TAG, "[BLE_SCAN] Scanner failed: $errorMsg")
            _isScanning.value = false
            _lastError.value = errorMsg
        }
    }

    @SuppressLint("MissingPermission")
    private fun processScanResult(result: ScanResult) {
        val scanRecord = result.scanRecord ?: return
        val rawData = scanRecord.getManufacturerSpecificData(BleConstants.MANUFACTURER_ID) ?: return

        val payload = BeaconPayload.fromByteArray(rawData)
        if (payload != null) {
            val rawDeviceName = try { result.device.name } catch (e: Exception) { null } ?: scanRecord.deviceName
            val resolvedName = payload.displayName.takeIf { it.isNotBlank() } ?: rawDeviceName
            val beacon = DiscoveredBeacon(
                deviceAddress = result.device.address,
                deviceName = resolvedName,
                rssi = result.rssi,
                payload = payload
            )
            Log.v(TAG, "[BLE_SCAN] Discovered node=${payload.nodeId}, name=${beacon.deviceName}, rssi=${result.rssi} dBm, sos=${payload.isSosActive}")
            onBeaconDiscovered(beacon)
        }
    }


@SuppressLint("MissingPermission")
fun startScanning(): Boolean {
    if (!PermissionUtils.hasAllRequiredPermissions(context)) {
        _lastError.value = "Missing Bluetooth permissions to scan"
        return false
    }

    if (bluetoothAdapter == null || !bluetoothAdapter.isEnabled) {
        _lastError.value = "Bluetooth is disabled"
        return false
    }

    scanner = bluetoothAdapter.bluetoothLeScanner
    if (scanner == null) {
        _lastError.value = "BluetoothLeScanner is unavailable"
        return false
    }

    if (scanCycleJob?.isActive == true) return true

    val filters = listOf(
        ScanFilter.Builder()
            .setServiceUuid(BleConstants.TRAILMESH_PARCEL_UUID)
            .build(),
        ScanFilter.Builder()
            .setManufacturerData(
                BleConstants.MANUFACTURER_ID,
                byteArrayOf()
            )
            .build()
    )

    val settings = ScanSettings.Builder()
        .setScanMode(ScanSettings.SCAN_MODE_BALANCED)
        .setCallbackType(ScanSettings.CALLBACK_TYPE_ALL_MATCHES)
        .setMatchMode(ScanSettings.MATCH_MODE_AGGRESSIVE)
        .build()

    scanCycleJob = scannerScope.launch {
        batteryOptimizer.powerMode.collectLatest {
            try {
                while (isActive) {
                    val config = batteryOptimizer.getCurrentDutyCycle()

                    try {
                        scanner?.startScan(filters, settings, scanCallback)
                        _isScanning.value = true
                        _lastError.value = null

                        delay(config.scanDurationMs)
                    } catch (e: Exception) {
                        Log.e(TAG, "BLE scan error: ${e.message}", e)
                        _lastError.value = e.message
                    } finally {
                        stopBleScan()
                    }

                    delay(config.scanRestDurationMs)
                }
            } finally {
                stopBleScan()
            }
        }
    }

    return true
}

@SuppressLint("MissingPermission")
private fun stopBleScan() {
    if (_isScanning.value && scanner != null) {
        try {
            if (PermissionUtils.hasAllRequiredPermissions(context)) {
                scanner?.stopScan(scanCallback)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error stopping BLE scan: ${e.message}", e)
        }
    }

    _isScanning.value = false
}



fun stopScanning() {
    scanCycleJob?.cancel()
    scanCycleJob = null
    stopBleScan()
    Log.d(TAG, "[BLE_SCAN] BLE scan stopped")
}

}
