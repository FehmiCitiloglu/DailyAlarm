package com.fehmicitiloglu.dailyalarm.util

import android.content.ContentResolver
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import android.provider.Settings
import androidx.core.net.toUri

data class AlarmSoundOption(
    val uri: String?,
    val title: String
)

object AlarmSoundHelper {
    const val SILENT_SOUND_URI = "silent"

    fun normalizeSoundUri(rawUri: String?): String? {
        val trimmed = rawUri?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return if (SILENT_SOUND_URI.equals(trimmed, ignoreCase = true)) {
            SILENT_SOUND_URI
        } else {
            trimmed
        }
    }

    fun isSilentSound(soundUri: String?): Boolean = normalizeSoundUri(soundUri) == SILENT_SOUND_URI

    fun getDefaultAlarmUri(): Uri? =
        RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

    fun getDefaultAlarmTitle(context: Context): String? {
        val actualUri = try {
            RingtoneManager.getActualDefaultRingtoneUri(context, RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getActualDefaultRingtoneUri(context, RingtoneManager.TYPE_NOTIFICATION)
        } catch (_: Exception) {
            null
        } ?: getDefaultAlarmUri()
        return actualUri?.let { resolveUriTitle(context, it) }
    }

    fun resolveSoundTitle(context: Context, soundUri: String?): String? {
        val normalized = normalizeSoundUri(soundUri) ?: return null
        if (normalized == SILENT_SOUND_URI) return null
        val uri = normalized.toUri()
        return resolveUriTitle(context, uri)
    }

    fun loadDeviceAlarmTones(context: Context): List<AlarmSoundOption> {
        return try {
            val manager = RingtoneManager(context).apply {
                setType(RingtoneManager.TYPE_ALARM)
            }
            val options = mutableListOf<AlarmSoundOption>()
            manager.cursor?.use { cursor ->
                while (cursor.moveToNext()) {
                    val title = cursor.getString(RingtoneManager.TITLE_COLUMN_INDEX)?.trim().orEmpty()
                    val uri = manager.getRingtoneUri(cursor.position)?.toString()
                    if (uri != null && title.isNotEmpty()) {
                        options += AlarmSoundOption(uri = uri, title = title)
                    }
                }
            }
            options.distinctBy { it.uri }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun resolveUriTitle(context: Context, uri: Uri): String? {
        val preferDisplayName = uri.scheme == ContentResolver.SCHEME_FILE ||
            (uri.scheme == ContentResolver.SCHEME_CONTENT &&
                uri.authority != Settings.AUTHORITY &&
                uri.authority?.contains("documents") == true)

        if (preferDisplayName) {
            queryDisplayName(context, uri)?.let { return it }
        }

        val ringtoneTitle = try {
            RingtoneManager.getRingtone(context, uri)?.getTitle(context)?.trim()
                ?.takeIf { it.isNotEmpty() && !it.equals("Unknown ringtone", ignoreCase = true) }
        } catch (_: Exception) {
            null
        }
        if (ringtoneTitle != null) return ringtoneTitle

        return queryDisplayName(context, uri)
            ?: uri.lastPathSegment
                ?.substringAfterLast('/')
                ?.trim()
                ?.takeIf { it.isNotEmpty() && it.any(Char::isLetter) }
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        if (uri.scheme != ContentResolver.SCHEME_CONTENT) return null
        return try {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx)?.trim()?.takeIf { it.isNotEmpty() } else null
                } else {
                    null
                }
            }
        } catch (_: Exception) {
            null
        }
    }
}

class AlarmSoundPreviewPlayer(private val context: Context) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val audioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    private var mediaPlayer: MediaPlayer? = null
    private var audioFocusRequest: AudioFocusRequest? = null

    fun play(
        soundUri: String?,
        onEnded: () -> Unit,
        onError: () -> Unit
    ) {
        stop()
        if (AlarmSoundHelper.isSilentSound(soundUri)) {
            onEnded()
            return
        }

        val targetUri = AlarmSoundHelper.normalizeSoundUri(soundUri)?.toUri()
            ?: AlarmSoundHelper.getDefaultAlarmUri()
        if (targetUri == null) {
            onError()
            return
        }

        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        audioFocusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(audioAttributes)
            .setOnAudioFocusChangeListener { focusChange ->
                if (focusChange == AudioManager.AUDIOFOCUS_LOSS ||
                    focusChange == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT
                ) {
                    mainHandler.post {
                        stop()
                        onEnded()
                    }
                }
            }
            .build()
            .also { audioManager.requestAudioFocus(it) }

        val player = MediaPlayer()
        mediaPlayer = player
        try {
            player.setAudioAttributes(audioAttributes)
            player.setDataSource(context, targetUri)
            player.isLooping = false
            player.setOnPreparedListener { prepared ->
                if (mediaPlayer === prepared) {
                    prepared.start()
                }
            }
            player.setOnCompletionListener { completed ->
                mainHandler.post {
                    if (mediaPlayer === completed) {
                        stop()
                        onEnded()
                    }
                }
            }
            player.setOnErrorListener { failedPlayer, _, _ ->
                mainHandler.post {
                    if (mediaPlayer === failedPlayer) {
                        stop()
                        onError()
                    }
                }
                true
            }
            player.prepareAsync()
        } catch (_: Exception) {
            stop()
            onError()
        }
    }

    fun stop() {
        val currentPlayer = mediaPlayer
        mediaPlayer = null
        currentPlayer?.let { player ->
            runCatching {
                if (player.isPlaying) player.stop()
            }
            runCatching { player.release() }
        }
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        audioFocusRequest?.let { request ->
            runCatching { audioManager.abandonAudioFocusRequest(request) }
        }
        audioFocusRequest = null
    }
}
