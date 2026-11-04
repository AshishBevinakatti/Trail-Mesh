package com.example.mini_project.mesh.checkpoint

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import com.example.mini_project.R
import com.example.mini_project.data.repository.CheckpointRepository
import com.example.mini_project.domain.geo.GeoDistance
import com.example.mini_project.domain.model.CheckpointCheckIn
import com.example.mini_project.domain.model.SharedLocation
import com.example.mini_project.domain.model.TrekCheckpoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

class CheckpointManager(
    private val context: Context,
    private val repository: CheckpointRepository,
    private val broadcastCreate: (TrekCheckpoint) -> Unit,
    private val broadcastCheckIn: (CheckpointCheckIn) -> Unit
) {
    private val scope = CoroutineScope(Dispatchers.IO)

    private val _checkpoints = MutableStateFlow<List<TrekCheckpoint>>(emptyList())
    val checkpoints: StateFlow<List<TrekCheckpoint>> = _checkpoints.asStateFlow()

    private val _checkIns = MutableStateFlow<Map<String, List<CheckpointCheckIn>>>(emptyMap())
    val checkIns: StateFlow<Map<String, List<CheckpointCheckIn>>> = _checkIns.asStateFlow()

    private val _isDescentMode = MutableStateFlow(false)
    val isDescentMode: StateFlow<Boolean> = _isDescentMode.asStateFlow()

    private var currentTrekId: String = "DEFAULT_TREK"

    // Track checkpoints alerted during return journey to avoid repeating alerts every second
    private val returnAlertedCheckpoints = mutableSetOf<String>()

    fun loadForTrek(trekId: String?) {
        val id = if (trekId.isNullOrBlank()) "DEFAULT_TREK" else trekId
        currentTrekId = id
        scope.launch {
            refreshData(id)
        }
    }

    private fun refreshData(trekId: String) {
        val cps = repository.getCheckpointsForTrek(trekId)
        val allCheckIns = repository.getCheckInsForTrek(trekId)
        val checkInMap = allCheckIns.groupBy { it.checkpointId }

        _checkpoints.value = cps
        _checkIns.value = checkInMap
    }

    fun getAllCheckpoints(): List<TrekCheckpoint> = _checkpoints.value

    fun getAllCheckIns(): List<CheckpointCheckIn> = _checkIns.value.values.flatten()

    fun getEffectiveTrekId(): String = currentTrekId

    /**
     * Erases all checkpoints and check-ins from both SQLite and memory.
     */
    fun clearAllCheckpoints() {
        scope.launch {
            repository.deleteAllCheckpoints()
            _checkpoints.value = emptyList()
            _checkIns.value = emptyMap()
            returnAlertedCheckpoints.clear()
        }
    }

    /**
     * Leader creates a new checkpoint at their current coordinates.
     */
    fun createCheckpoint(
        trekId: String,
        name: String,
        latitude: Double,
        longitude: Double,
        altitude: Double = 0.0,
        radiusMeters: Float = 20.0f,
        creatorId: String,
        creatorName: String
    ): TrekCheckpoint {
        val effectiveTrekId = if (trekId.isBlank()) currentTrekId else trekId
        val nextSeq = (_checkpoints.value.maxOfOrNull { it.sequenceNumber } ?: 0) + 1
        val checkpoint = TrekCheckpoint(
            checkpointId = UUID.randomUUID().toString(),
            trekId = effectiveTrekId,
            sequenceNumber = nextSeq,
            name = name.ifBlank { "Checkpoint #$nextSeq" },
            latitude = latitude,
            longitude = longitude,
            altitude = altitude,
            radiusMeters = radiusMeters,
            creatorId = creatorId,
            creatorName = creatorName,
            createdAt = System.currentTimeMillis()
        )

        scope.launch {
            repository.saveCheckpoint(checkpoint)

            // Leader is physically present at the checkpoint when created, so auto-check in
            val checkIn = CheckpointCheckIn(
                checkpointId = checkpoint.checkpointId,
                trekId = effectiveTrekId,
                hikerId = creatorId,
                hikerName = creatorName,
                checkedInAt = System.currentTimeMillis()
            )
            repository.recordCheckIn(checkIn)
            refreshData(effectiveTrekId)

            // Broadcast checkpoint creation packet over BLE mesh
            broadcastCreate(checkpoint)
            // Broadcast leader check-in packet
            broadcastCheckIn(checkIn)
        }
        return checkpoint
    }

    /**
     * Triggered when a CHECKPOINT_CREATE packet arrives from another node over the mesh.
     */
    fun handleIncomingCheckpoint(checkpoint: TrekCheckpoint) {
        scope.launch {
            repository.saveCheckpoint(checkpoint)
            refreshData(currentTrekId)
        }
    }

    /**
     * Triggered when a CHECKPOINT_CHECKIN packet arrives from another hiker over the mesh.
     */
    fun handleIncomingCheckIn(checkIn: CheckpointCheckIn) {
        scope.launch {
            repository.recordCheckIn(checkIn)
            refreshData(currentTrekId)
        }
    }

    /**
     * Autonomous GPS Geofencing:
     * Compares current hiker GPS location with active checkpoints.
     * Handles both ascent check-ins and return/descent arrival alerts.
     */
    fun evaluateGeofence(
        location: SharedLocation,
        localNodeId: String,
        localDisplayName: String,
        onReached: (checkpoint: TrekCheckpoint, isReturn: Boolean, isFinalReturn: Boolean) -> Unit = { _, _, _ -> }
    ) {
        val currentList = _checkpoints.value
        if (currentList.isEmpty()) return

        val lowestSeq = currentList.minOfOrNull { it.sequenceNumber } ?: 1
        val highestCheckedInSeq = currentList
            .filter { repository.hasHikerCheckedIn(it.checkpointId, localNodeId) }
            .maxOfOrNull { it.sequenceNumber } ?: 0

        currentList.forEach { cp ->
            val distance = GeoDistance.haversineMeters(
                location.latitude,
                location.longitude,
                cp.latitude,
                cp.longitude
            )

            if (distance <= cp.radiusMeters) {
                val hasCheckedIn = repository.hasHikerCheckedIn(cp.checkpointId, localNodeId)

                // CASE 1: Ascent Check-In (first time reaching this checkpoint on the way up)
                if (!hasCheckedIn) {
                    val checkIn = CheckpointCheckIn(
                        checkpointId = cp.checkpointId,
                        trekId = currentTrekId,
                        hikerId = localNodeId,
                        hikerName = localDisplayName,
                        checkedInAt = System.currentTimeMillis()
                    )

                    scope.launch {
                        repository.recordCheckIn(checkIn)
                        refreshData(currentTrekId)
                        broadcastCheckIn(checkIn)
                    }

                    // Sound, vibration and notification for regular checkpoint arrival
                    playAlertSound(context)
                    vibrateCheckpointArrival(context, isFinal = false)
                    showCheckpointNotification(
                        context = context,
                        title = "🚩 Reached Checkpoint #${cp.sequenceNumber}: ${cp.name}",
                        message = "You have checked in at ${cp.name}. GPS geofence recorded.",
                        isFinal = false
                    )

                    onReached(cp, false, false)
                }

                // CASE 2: Return Journey / Descent Arrival Alert
                // If in Descent Mode OR the hiker already visited higher checkpoints and is coming back:
                val isReturning = _isDescentMode.value || (highestCheckedInSeq > cp.sequenceNumber)
                if (isReturning && cp.checkpointId !in returnAlertedCheckpoints) {
                    returnAlertedCheckpoints.add(cp.checkpointId)
                    val isFinalReturn = (cp.sequenceNumber == lowestSeq)

                    // Play audible alert sound + vibration + high-priority notification
                    playAlertSound(context)
                    vibrateCheckpointArrival(context, isFinal = isFinalReturn)

                    val notifTitle = if (isFinalReturn) {
                        "🎉 Return Trek Complete!"
                    } else {
                        "🚩 Reached Checkpoint #${cp.sequenceNumber}: ${cp.name} (Descent)"
                    }
                    val notifBody = if (isFinalReturn) {
                        "You have safely returned to the final base checkpoint: ${cp.name}!"
                    } else {
                        "Descending safely along the marked trail."
                    }

                    showCheckpointNotification(
                        context = context,
                        title = notifTitle,
                        message = notifBody,
                        isFinal = isFinalReturn
                    )

                    onReached(cp, true, isFinalReturn)
                }
            }
        }
    }

    /**
     * Plays a clear audible notification chime / tone.
     */
    private fun playAlertSound(context: Context) {
        try {
            val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            val ringtone = soundUri?.let { RingtoneManager.getRingtone(context.applicationContext, it) }
            if (ringtone != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                    ringtone.audioAttributes = AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                }
                ringtone.play()
            } else {
                val tg = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 100)
                tg.startTone(ToneGenerator.TONE_PROP_BEEP2, 500)
            }
        } catch (e: Exception) {
            try {
                val tg = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 100)
                tg.startTone(ToneGenerator.TONE_PROP_BEEP2, 500)
            } catch (ignored: Exception) {}
        }
    }

    /**
     * Vibration feedback: celebration pattern for final return base checkpoint, standard buzz for checkpoints.
     */
    private fun vibrateCheckpointArrival(context: Context, isFinal: Boolean) {
        try {
            val pattern = if (isFinal) {
                // Celebratory arrival pattern: buzz-buzz-BUZZZZ
                longArrayOf(0, 250, 100, 250, 100, 600)
            } else {
                longArrayOf(0, 200, 100, 300)
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vibratorManager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vibratorManager?.defaultVibrator?.vibrate(
                    VibrationEffect.createWaveform(pattern, -1)
                )
            } else {
                @Suppress("DEPRECATION")
                val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                @Suppress("DEPRECATION")
                vibrator?.vibrate(pattern, -1)
            }
        } catch (e: Exception) {
            // Ignore vibration error
        }
    }

    /**
     * Displays a high-priority heads-up status bar notification with sound and vibration.
     */
    private fun showCheckpointNotification(
        context: Context,
        title: String,
        message: String,
        isFinal: Boolean
    ) {
        try {
            val app = context.applicationContext
            val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val channelId = "trailmesh_checkpoint_alerts"

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    channelId,
                    "Checkpoint & Descent Alerts",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Audible alerts when reaching trail checkpoints and return base"
                    enableVibration(true)
                    vibrationPattern = longArrayOf(0, 300, 150, 300, 150, 500)
                }
                nm.createNotificationChannel(channel)
            }

            val launchIntent = app.packageManager.getLaunchIntentForPackage(app.packageName)
            val pendingIntent = launchIntent?.let {
                val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M)
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                else
                    PendingIntent.FLAG_UPDATE_CURRENT
                PendingIntent.getActivity(app, 991, it, flags)
            }

            val builder = NotificationCompat.Builder(app, channelId)
                .setSmallIcon(com.example.mini_project.R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(message)
                .setStyle(NotificationCompat.BigTextStyle().bigText(message))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setDefaults(NotificationCompat.DEFAULT_ALL)
                .setAutoCancel(true)

            if (pendingIntent != null) {
                builder.setContentIntent(pendingIntent)
            }

            val notification = builder.build()
            nm.notify(if (isFinal) 9991 else 9992, notification)
        } catch (e: Exception) {
            // Ignore notification error
        }
    }

    fun toggleDescentMode() {
        _isDescentMode.update { !it }
    }

    fun deleteCheckpoint(checkpointId: String) {
        scope.launch {
            repository.deleteCheckpoint(checkpointId)
            refreshData(currentTrekId)
        }
    }

    /**
     * In Return Descent Mode, return checkpoints in reverse sequence (Summit -> Base).
     */
    fun getDescentCheckpoints(): List<TrekCheckpoint> {
        return _checkpoints.value.sortedByDescending { it.sequenceNumber }
    }
}
