package com.example.mini_project.ble.advertiser

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.bluetooth.le.BluetoothLeAdvertiser
import android.content.Context
import android.util.Log
import com.example.mini_project.ble.BleConstants
import com.example.mini_project.ui.screens.permissions.PermissionUtils
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class BleAdvertiser(
    private val context: Context,
    private val bluetoothAdapter: BluetoothAdapter?
) {
    companion object {
        private const val TAG = "BleAdvertiser"
    }

    private var advertiser: BluetoothLeAdvertiser? = null

    private val _isAdvertising = MutableStateFlow(false)
    val isAdvertising: StateFlow<Boolean> = _isAdvertising.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private val advertiseCallback = object : AdvertiseCallback() {
        override fun onStartSuccess(settingsInEffect: AdvertiseSettings?) {
            super.onStartSuccess(settingsInEffect)
            Log.d(TAG, "[BLE_ADV] Advertising started successfully with TxPower=${settingsInEffect?.txPowerLevel}")
            _isAdvertising.value = true
            _lastError.value = null
        }

        override fun onStartFailure(errorCode: Int) {
            super.onStartFailure(errorCode)
            val errorMsg = when (errorCode) {
                ADVERTISE_FAILED_ALREADY_STARTED -> "Advertising already active"
                ADVERTISE_FAILED_DATA_TOO_LARGE -> "Advertise packet exceeds 31 bytes limit"
                ADVERTISE_FAILED_FEATURE_UNSUPPORTED -> "BLE Multi-Advertising not supported by hardware"
                ADVERTISE_FAILED_INTERNAL_ERROR -> "BLE controller internal error"
                ADVERTISE_FAILED_TOO_MANY_ADVERTISERS -> "Exceeded max active advertisers"
                else -> "Advertise error $errorCode"
            }
            Log.e(TAG, "[BLE_ADV] Advertising start failed: $errorMsg")
            _isAdvertising.value = false
            _lastError.value = errorMsg
        }
    }

    @SuppressLint("MissingPermission")
    fun startAdvertising(payload: BeaconPayload): Boolean {
        if (!PermissionUtils.hasAllRequiredPermissions(context)) {
            _lastError.value = "Missing Bluetooth permissions"
            Log.w(TAG, "[BLE_ADV] Missing Bluetooth permissions to advertise")
            return false
        }

        if (bluetoothAdapter == null || !bluetoothAdapter.isEnabled) {
            _lastError.value = "Bluetooth is disabled"
            Log.w(TAG, "[BLE_ADV] Bluetooth is disabled")
            return false
        }

        if (!bluetoothAdapter.isMultipleAdvertisementSupported) {
            _lastError.value = "Device hardware does not support BLE Peripheral advertising"
            Log.e(TAG, "[BLE_ADV] Multiple advertisement unsupported")
            return false
        }

        advertiser = bluetoothAdapter.bluetoothLeAdvertiser
        if (advertiser == null) {
            _lastError.value = "BluetoothLeAdvertiser is unavailable"
            return false
        }

        val settings = AdvertiseSettings.Builder()
            .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_BALANCED)
            .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_HIGH)
            .setConnectable(true)
            .setTimeout(0) // Run until explicitly stopped
            .build()

        val advertiseData = AdvertiseData.Builder()
            .addManufacturerData(BleConstants.MANUFACTURER_ID, payload.toByteArray())
            .setIncludeDeviceName(false)
            .setIncludeTxPowerLevel(false)
            .build()

        val scanResponse = AdvertiseData.Builder()
            .addServiceUuid(BleConstants.TRAILMESH_PARCEL_UUID)
            .setIncludeDeviceName(false)
            .build()

        try {
            advertiser?.startAdvertising(settings, advertiseData, scanResponse, advertiseCallback)
            Log.d(TAG, "[BLE_ADV] Requested advertising start for node ${payload.nodeId}")
            return true
        } catch (e: Exception) {
            Log.e(TAG, "[BLE_ADV] Exception while starting advertising: ${e.message}", e)
            _lastError.value = e.message
            _isAdvertising.value = false
            return false
        }
    }

    @SuppressLint("MissingPermission")
    fun stopAdvertising() {
        if (_isAdvertising.value && advertiser != null) {
            try {
                if (PermissionUtils.hasAllRequiredPermissions(context)) {
                    advertiser?.stopAdvertising(advertiseCallback)
                }
            } catch (e: Exception) {
                Log.e(TAG, "[BLE_ADV] Exception while stopping advertising: ${e.message}")
            }
        }
        _isAdvertising.value = false
        Log.d(TAG, "[BLE_ADV] Advertising stopped")
    }
}
