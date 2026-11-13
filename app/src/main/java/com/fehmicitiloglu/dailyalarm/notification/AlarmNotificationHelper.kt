package com.fehmicitiloglu.dailyalarm.notification

import android.app.ActivityOptions
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import com.fehmicitiloglu.dailyalarm.R
import com.fehmicitiloglu.dailyalarm.domain.model.Alarm
import com.fehmicitiloglu.dailyalarm.receiver.AlarmActionReceiver
import com.fehmicitiloglu.dailyalarm.ui.ringing.AlarmRingingActivity
import com.fehmicitiloglu.dailyalarm.util.AppLocaleHelper
import java.time.format.DateTimeFormatter

class AlarmNotificationHelper(private val context: Context) {
    private val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    private val localizedContext: Context
        get() = AppLocaleHelper.wrapContext(context)

    init {
        val loc = localizedContext
        val alarmChannel = NotificationChannel(
            ALARM_CHANNEL_ID,
            loc.getString(R.string.channel_ringing_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = loc.getString(R.string.channel_ringing_desc)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            // The service owns looping sound/vibration and respects each alarm's vibration setting.
            setSound(null, null)
            enableVibration(false)
        }
        val preAlarmChannel = NotificationChannel(
            PRE_ALARM_CHANNEL_ID,
            loc.getString(R.string.channel_upcoming_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = loc.getString(R.string.channel_upcoming_desc)
        }
        notificationManager.createNotificationChannel(alarmChannel)
        notificationManager.createNotificationChannel(preAlarmChannel)
    }

    private fun actionIntent(alarmId: Long, action: String): PendingIntent = PendingIntent.getBroadcast(
        context, 0, Intent(context, AlarmActionReceiver::class.java).apply {
            this.action = action
            data = Uri.parse("dailyalarm://alarm/$alarmId/action/$action")
            putExtra(AlarmActionReceiver.EXTRA_ALARM_ID, alarmId)
        }, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    fun buildRingingNotification(alarm: Alarm): Notification {
        val loc = localizedContext
        val ringingIntent = Intent(context, AlarmRingingActivity::class.java).apply {
            data = Uri.parse("dailyalarm://alarm/${alarm.id}/ringing")
            putExtra(AlarmRingingActivity.EXTRA_ALARM_ID, alarm.id)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val options = when {
            Build.VERSION.SDK_INT >= 36 -> ActivityOptions.makeBasic().apply {
                setPendingIntentCreatorBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOW_ALWAYS)
            }.toBundle()
            Build.VERSION.SDK_INT >= 35 -> ActivityOptions.makeBasic().apply {
                @Suppress("DEPRECATION")
                setPendingIntentCreatorBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
            }.toBundle()
            else -> null
        }
        val fullScreenIntent = PendingIntent.getActivity(
            context, 0, ringingIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE, options
        )
        val defaultTitle = loc.getString(R.string.default_alarm_title)
        val builder = NotificationCompat.Builder(loc, ALARM_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_alarm_notification)
            .setContentTitle(alarm.title.ifBlank { defaultTitle })
            .setContentText(loc.getString(R.string.notif_ringing_text, alarm.snoozeDurationMinutes))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setOnlyAlertOnce(true)
            .setContentIntent(fullScreenIntent)
            .addAction(R.drawable.ic_alarm_notification, loc.getString(R.string.action_snooze), actionIntent(alarm.id, AlarmActionReceiver.ACTION_SNOOZE))
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, loc.getString(R.string.action_dismiss), actionIntent(alarm.id, AlarmActionReceiver.ACTION_DISMISS))
        if (Build.VERSION.SDK_INT < 34 || notificationManager.canUseFullScreenIntent()) {
            builder.setFullScreenIntent(fullScreenIntent, true)
        }
        return builder.build()
    }

    fun showPreAlarmNotification(alarm: Alarm, minutesUntil: Int) {
        val loc = localizedContext
        val pattern = if (android.text.format.DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm a"
        val time = alarm.time.format(DateTimeFormatter.ofPattern(pattern, AppLocaleHelper.currentLocale(loc)))
        val title = alarm.title.ifBlank { loc.getString(R.string.default_alarm_title) }
        val notification = NotificationCompat.Builder(loc, PRE_ALARM_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_alarm_notification)
            .setContentTitle(loc.getString(R.string.notif_upcoming_title, title))
            .setContentText(loc.getString(R.string.notif_upcoming_text, minutesUntil, time))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setAutoCancel(true)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, loc.getString(R.string.action_skip_today_short), actionIntent(alarm.id, AlarmActionReceiver.ACTION_SKIP_TODAY))
            .build()
        notificationManager.notify(getPreAlarmNotificationId(alarm.id), notification)
    }

    fun cancelNotification(alarmId: Long) {
        notificationManager.cancel(getNotificationId(alarmId))
        notificationManager.cancel(getPreAlarmNotificationId(alarmId))
    }

    companion object {
        // New channel migrates old installations away from duplicated notification sound/vibration.
        const val ALARM_CHANNEL_ID = "ringing_alarms_v2"
        const val PRE_ALARM_CHANNEL_ID = "pre_alarm_notification_channel"
        fun getNotificationId(alarmId: Long): Int = (alarmId.hashCode() and Int.MAX_VALUE).coerceAtLeast(1)
        fun getPreAlarmNotificationId(alarmId: Long): Int = getNotificationId(alarmId) xor Int.MIN_VALUE
    }
}
