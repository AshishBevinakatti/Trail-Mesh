package com.example.mini_project.ble.service

import android.Manifest
import android.app.ForegroundServiceStartNotAllowedException
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.mini_project.MainActivity
import com.example.mini_project.R

/**
 * Keeps the TrailMesh process in the foreground with a `connectedDevice` type
 * while BLE mesh advertising, scanning, and multi-hop relay are active so Android
 * does not aggressively throttle or kill background discovery.
 *
 * Radio ownership remains in MainViewModel; tapping "Stop" in the notification
 * invokes [onStopRequested] so the radio and service shut down together cleanly.
 */
class TrailMeshService : Service() {

    companion object {
        private const val TAG = "TrailMeshService"
        private const val CHANNEL_ID = "trailmesh_mesh_service"
        private const val NOTIFICATION_ID = 4101

        const val ACTION_START = "com.example.mini_project.action.MESH_START"
        const val ACTION_UPDATE_STATE = "com.example.mini_project.action.MESH_UPDATE_STATE"
        const val ACTION_STOP = "com.example.mini_project.action.MESH_STOP"

        const val EXTRA_SOS_ACTIVE = "extra_sos_active"
        const val EXTRA_CONNECTED_COUNT = "extra_connected_count"

        @Volatile
        var isRunning: Boolean = false
            private set

        /** Registered by MainViewModel so the notification's Stop button tears down BLE cleanly. */
        @Volatile
        var onStopRequested: (() -> Unit)? = null

        fun start(context: Context, sosActive: Boolean = false, connectedCount: Int = 0) {
            val app = context.applicationContext
            if (!hasConnectedDevicePermission(app)) {
                Log.w(TAG, "Skipping foreground service start: missing connectedDevice permissions")
                return
            }
            val intent = Intent(app, TrailMeshService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_SOS_ACTIVE, sosActive)
                putExtra(EXTRA_CONNECTED_COUNT, connectedCount.coerceAtLeast(0))
            }
            try {
                ContextCompat.startForegroundService(app, intent)
            } catch (e: Exception) {
                Log.w(TAG, "Could not start TrailMeshService: ${e.javaClass.simpleName}: ${e.message}")
            }
        }

        fun updateState(context: Context, sosActive: Boolean, connectedCount: Int) {
            if (!isRunning) return
            val app = context.applicationContext
            val intent = Intent(app, TrailMeshService::class.java).apply {
                action = ACTION_UPDATE_STATE
                putExtra(EXTRA_SOS_ACTIVE, sosActive)
                putExtra(EXTRA_CONNECTED_COUNT, connectedCount.coerceAtLeast(0))
            }
            try {
                app.startService(intent)
            } catch (e: Exception) {
                Log.w(TAG, "Could not update TrailMeshService state: ${e.javaClass.simpleName}: ${e.message}")
            }
        }

        fun stop(context: Context) {
            val app = context.applicationContext
            if (!isRunning) return
            try {
                app.stopService(Intent(app, TrailMeshService::class.java))
            } catch (e: Exception) {
                Log.w(TAG, "Could not stop TrailMeshService: ${e.javaClass.simpleName}: ${e.message}")
            }
        }

        fun hasConnectedDevicePermission(context: Context): Boolean {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
                    PackageManager.PERMISSION_GRANTED ||
                    ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) ==
                    PackageManager.PERMISSION_GRANTED ||
                    ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_ADVERTISE) ==
                    PackageManager.PERMISSION_GRANTED
            } else {
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
                    PackageManager.PERMISSION_GRANTED ||
                    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
                    PackageManager.PERMISSION_GRANTED
            }
        }
    }

    private var currentSosActive: Boolean = false
    private var currentConnectedCount: Int = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                Log.d(TAG, "Stop requested via notification")
                isRunning = false
                try {
                    onStopRequested?.invoke()
                } catch (e: Exception) {
                    Log.w(TAG, "Stop callback failed: ${e.message}")
                }
                stopForegroundCompat()
                stopSelf()
                return START_NOT_STICKY
            }

            ACTION_UPDATE_STATE -> {
                currentSosActive = intent.getBooleanExtra(EXTRA_SOS_ACTIVE, currentSosActive)
                currentConnectedCount = intent.getIntExtra(EXTRA_CONNECTED_COUNT, currentConnectedCount)
                    .coerceAtLeast(0)
                if (isRunning) {
                    updateNotification(buildNotification(currentSosActive, currentConnectedCount))
                } else {
                    enterForeground(currentSosActive, currentConnectedCount)
                }
                return START_NOT_STICKY
            }

            else -> {
                currentSosActive = intent?.getBooleanExtra(EXTRA_SOS_ACTIVE, false) ?: false
                currentConnectedCount = (intent?.getIntExtra(EXTRA_CONNECTED_COUNT, 0) ?: 0)
                    .coerceAtLeast(0)
                enterForeground(currentSosActive, currentConnectedCount)
                return START_NOT_STICKY
            }
        }
    }

    private fun enterForeground(sosActive: Boolean, connectedCount: Int) {
        if (!hasConnectedDevicePermission(this)) {
            Log.w(TAG, "Cannot enter foreground without Bluetooth permissions; stopping")
            isRunning = false
            stopSelf()
            return
        }
        val notification = buildNotification(sosActive, connectedCount)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            isRunning = true
            Log.d(TAG, "Entered foreground (sos=$sosActive, peers=$connectedCount)")
        } catch (e: SecurityException) {
            Log.w(TAG, "Foreground service SecurityException: ${e.message}")
            isRunning = false
            stopSelf()
        } catch (e: Exception) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                e is ForegroundServiceStartNotAllowedException
            ) {
                Log.w(TAG, "Foreground service start not allowed from background: ${e.message}")
            } else {
                Log.e(TAG, "Failed to enter foreground: ${e.message}", e)
            }
            isRunning = false
            stopSelf()
        }
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Mesh Background Service",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Keeps TrailMesh BLE discovery and SOS relay active while the screen is off."
            setShowBadge(false)
            enableVibration(false)
            setSound(null, null)
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(sosActive: Boolean, connectedCount: Int): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, TrailMeshService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = if (sosActive) {
            "TrailMesh SOS Active"
        } else {
            "TrailMesh Active"
        }
        val content = when {
            sosActive -> "Broadcasting distress alert across nearby trekkers"
            connectedCount == 1 -> "1 peer connected · Relay active"
            connectedCount > 1 -> "$connectedCount peers connected · Relay active"
            else -> "Listening for nearby trekkers"
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(content)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openPending)
            .addAction(0, "Stop", stopPending)
            .build()
    }

    private fun updateNotification(notification: Notification) {
        try {
            val manager = getSystemService(NotificationManager::class.java) ?: return
            manager.notify(NOTIFICATION_ID, notification)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to update notification: ${e.message}")
        }
    }

    private fun stopForegroundCompat() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
        } catch (e: Exception) {
            Log.w(TAG, "stopForeground failed: ${e.message}")
        }
    }

    override fun onDestroy() {
        isRunning = false
        stopForegroundCompat()
        super.onDestroy()
    }
}
