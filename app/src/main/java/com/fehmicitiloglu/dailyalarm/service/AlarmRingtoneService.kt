package com.fehmicitiloglu.dailyalarm.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.core.net.toUri
import com.fehmicitiloglu.dailyalarm.data.database.AlarmDatabase
import com.fehmicitiloglu.dailyalarm.data.repository.AlarmRepositoryImpl
import com.fehmicitiloglu.dailyalarm.domain.model.Alarm
import com.fehmicitiloglu.dailyalarm.domain.model.AlarmHistory
import com.fehmicitiloglu.dailyalarm.domain.model.HistoryStatus
import com.fehmicitiloglu.dailyalarm.notification.AlarmNotificationHelper
import com.fehmicitiloglu.dailyalarm.util.AlarmSoundHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.LocalTime

class AlarmRingtoneService : Service() {
    private val serviceScope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())
    private val alarms = linkedMapOf<Long, Alarm>()
    private val timeouts = mutableMapOf<Long, Job>()
    private var mediaPlayer: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var audioFocus: AudioFocusRequest? = null
    private val notificationHelper by lazy { AlarmNotificationHelper(this) }
    private val audioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val alarmId = intent?.getLongExtra(EXTRA_ALARM_ID, -1L) ?: -1L
        if (intent?.action == ACTION_STOP_SERVICE) {
            removeAlarm(alarmId)
            return START_NOT_STICKY
        }
        if (intent?.action != ACTION_START_SERVICE || alarmId <= 0) {
            if (alarms.isEmpty()) stopSelf()
            return START_NOT_STICKY
        }
        val alarm = Alarm(
            id = alarmId,
            title = intent.getStringExtra(EXTRA_TITLE).orEmpty(),
            time = LocalTime.ofSecondOfDay(intent.getLongExtra(EXTRA_TIME, 0L).coerceIn(0L, 86399L)),
            soundUri = intent.getStringExtra(EXTRA_SOUND),
            vibrationEnabled = intent.getBooleanExtra(EXTRA_VIBRATE, true),
            snoozeDurationMinutes = intent.getIntExtra(EXTRA_SNOOZE, 5)
        )
        // Promote synchronously, before database/disk/audio work, to meet Android's deadline.
        startForeground(AlarmNotificationHelper.getNotificationId(alarmId), notificationHelper.buildRingingNotification(alarm))
        alarms.remove(alarmId)
        alarms[alarmId] = alarm
        activeIds.value = alarms.keys.toSet()
        acquireWakeLock()
        playAlarm(alarm)
        timeouts.remove(alarmId)?.cancel()
        timeouts[alarmId] = serviceScope.launch {
            delay(RING_TIMEOUT_MILLIS)
            try {
                val db = AlarmDatabase.getInstance(applicationContext)
                val repository = AlarmRepositoryImpl(db.alarmDao(), db.alarmExceptionDao(), db.alarmPauseDao(), db.alarmHistoryDao())
                repository.addHistory(AlarmHistory(alarmId = alarmId, status = HistoryStatus.MISSED))
                if (repository.getAlarmById(alarmId)?.isOneShot == true) {
                    repository.toggleAlarm(alarmId, false)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Could not record timed out alarm", e)
            }
            removeAlarm(alarmId)
        }
        return START_NOT_STICKY
    }

    private fun removeAlarm(alarmId: Long) {
        val wasPlaying = alarms.keys.lastOrNull() == alarmId
        alarms.remove(alarmId)
        timeouts.remove(alarmId)?.cancel()
        activeIds.value = alarms.keys.toSet()
        if (alarms.isEmpty()) {
            stopRinging()
            stopForeground(STOP_FOREGROUND_REMOVE)
            notificationHelper.cancelNotification(alarmId)
            stopSelf()
        } else {
            val remaining = alarms.values.last()
            startForeground(AlarmNotificationHelper.getNotificationId(remaining.id), notificationHelper.buildRingingNotification(remaining))
            notificationHelper.cancelNotification(alarmId)
            if (wasPlaying) playAlarm(remaining)
        }
    }

    private fun acquireWakeLock() {
        if (wakeLock == null) {
            val powerManager = getSystemService(POWER_SERVICE) as PowerManager
            wakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "DailyAlarm::Ringing").apply {
                setReferenceCounted(false)
            }
        }
        wakeLock?.acquire(RING_TIMEOUT_MILLIS + 60_000L)
    }

    private fun playAlarm(alarm: Alarm) {
        stopAudio()
        stopVibration()
        if (!AlarmSoundHelper.isSilentSound(alarm.soundUri)) {
            val audioManager = getSystemService(AUDIO_SERVICE) as AudioManager
            audioFocus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(audioAttributes)
                .setOnAudioFocusChangeListener { }
                .build().also { audioManager.requestAudioFocus(it) }
            val defaultUri = AlarmSoundHelper.getDefaultAlarmUri()
            val selectedUri = AlarmSoundHelper.normalizeSoundUri(alarm.soundUri)?.toUri() ?: defaultUri
            startAudio(selectedUri, fallback = selectedUri != defaultUri, defaultUri = defaultUri)
        }
        if (alarm.vibrationEnabled) {
            vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (getSystemService(VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                (getSystemService(VIBRATOR_SERVICE) as Vibrator)
            }
            val effect = VibrationEffect.createWaveform(longArrayOf(0, 500, 500), 0)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                vibrator?.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(effect, audioAttributes)
            }
        }
    }

    private fun startAudio(uri: Uri?, fallback: Boolean, defaultUri: Uri?) {
        val player = MediaPlayer()
        mediaPlayer = player
        fun failed() {
            if (mediaPlayer !== player) return
            mediaPlayer = null
            player.release()
            if (fallback) startAudio(defaultUri, fallback = false, defaultUri = defaultUri)
        }
        try {
            player.setAudioAttributes(audioAttributes)
            player.setDataSource(this, requireNotNull(uri))
            player.isLooping = true
            player.setOnPreparedListener { if (mediaPlayer === it) it.start() }
            player.setOnErrorListener { _, _, _ -> failed(); true }
            player.prepareAsync()
        } catch (e: Exception) {
            Log.e(TAG, "Could not play ringtone", e)
            failed()
        }
    }

    private fun stopAudio() {
        val oldPlayer = mediaPlayer
        mediaPlayer = null
        oldPlayer?.release()
        val audioManager = getSystemService(AUDIO_SERVICE) as AudioManager
        audioFocus?.let(audioManager::abandonAudioFocusRequest)
        audioFocus = null
    }

    private fun stopVibration() {
        vibrator?.cancel()
        vibrator = null
    }

    private fun stopRinging() {
        stopAudio()
        stopVibration()
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
    }

    override fun onDestroy() {
        stopRinging()
        alarms.keys.forEach(notificationHelper::cancelNotification)
        alarms.clear()
        activeIds.value = emptySet()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "AlarmRingtoneService"
        private const val RING_TIMEOUT_MILLIS = 10 * 60_000L
        private const val EXTRA_TITLE = "alarm_title"
        private const val EXTRA_TIME = "alarm_time"
        private const val EXTRA_SOUND = "alarm_sound"
        private const val EXTRA_VIBRATE = "alarm_vibrate"
        private const val EXTRA_SNOOZE = "alarm_snooze"
        const val EXTRA_ALARM_ID = "extra_alarm_id"
        const val ACTION_START_SERVICE = "com.fehmicitiloglu.dailyalarm.START_RINGING"
        const val ACTION_STOP_SERVICE = "com.fehmicitiloglu.dailyalarm.STOP_RINGING"
        private val activeIds = MutableStateFlow<Set<Long>>(emptySet())
        val activeAlarmIds = activeIds.asStateFlow()

        fun start(context: Context, alarm: Alarm) {
            val intent = Intent(context, AlarmRingtoneService::class.java).apply {
                action = ACTION_START_SERVICE
                putExtra(EXTRA_ALARM_ID, alarm.id)
                putExtra(EXTRA_TITLE, alarm.title)
                putExtra(EXTRA_TIME, alarm.time.toSecondOfDay().toLong())
                putExtra(EXTRA_SOUND, alarm.soundUri)
                putExtra(EXTRA_VIBRATE, alarm.vibrationEnabled)
                putExtra(EXTRA_SNOOZE, alarm.snoozeDurationMinutes)
            }
            context.startForegroundService(intent)
        }

        fun stop(context: Context, alarmId: Long) {
            // An old notification must not stop a different ringing alarm.
            if (alarmId !in activeIds.value) return
            try {
                context.startService(Intent(context, AlarmRingtoneService::class.java).apply {
                    action = ACTION_STOP_SERVICE
                    putExtra(EXTRA_ALARM_ID, alarmId)
                })
            } catch (_: IllegalStateException) {
            }
        }
    }
}
