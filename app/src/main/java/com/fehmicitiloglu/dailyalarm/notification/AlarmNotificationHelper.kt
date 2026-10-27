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
import com.fehmicitiloglu.dailyalarm.domain.model.Alarm
import com.fehmicitiloglu.dailyalarm.receiver.AlarmActionReceiver
import com.fehmicitiloglu.dailyalarm.ui.ringing.AlarmRingingActivity
import java.time.format.DateTimeFormatter

class AlarmNotificationHelper(private val context: Context) {
    private val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    init {
        val alarmChannel = NotificationChannel(ALARM_CHANNEL_ID, "Ringing alarms", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Alarm controls and lock-screen alerts; sound is played by the alarm service"
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            // The service owns looping sound/vibration and respects each alarm's vibration setting.
            setSound(null, null)
            enableVibration(false)
        }
        val preAlarmChannel = NotificationChannel(PRE_ALARM_CHANNEL_ID, "Upcoming alarms", NotificationManager.IMPORTANCE_LOW).apply {
            description = "Notifications for upcoming alarms"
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
        val ringingIntent = Intent(context, AlarmRingingActivity::class.java).apply {
            data = Uri.parse("dailyalarm://alarm/${alarm.id}/ringing")
            putExtra(AlarmRingingActivity.EXTRA_ALARM_ID, alarm.id)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val options = if (Build.VERSION.SDK_INT >= 35) {
            ActivityOptions.makeBasic().apply {
                setPendingIntentCreatorBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
            }.toBundle()
        } else null
        val fullScreenIntent = PendingIntent.getActivity(
            context, 0, ringingIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE, options
        )
        val builder = NotificationCompat.Builder(context, ALARM_CHANNEL_ID)
            .setSmallIcon(com.fehmicitiloglu.dailyalarm.R.drawable.ic_alarm_notification)
            .setContentTitle(alarm.title.ifBlank { "Alarm" })
            .setContentText("Alarm ringing · Snooze for ${alarm.snoozeDurationMinutes} min")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setOnlyAlertOnce(true)
            .setContentIntent(fullScreenIntent)
            .addAction(com.fehmicitiloglu.dailyalarm.R.drawable.ic_alarm_notification, "Snooze", actionIntent(alarm.id, AlarmActionReceiver.ACTION_SNOOZE))
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Dismiss", actionIntent(alarm.id, AlarmActionReceiver.ACTION_DISMISS))
        if (Build.VERSION.SDK_INT < 34 || notificationManager.canUseFullScreenIntent()) {
            builder.setFullScreenIntent(fullScreenIntent, true)
        }
        return builder.build()
    }

    fun showPreAlarmNotification(alarm: Alarm, minutesUntil: Int) {
        val pattern = if (android.text.format.DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm a"
        val time = alarm.time.format(DateTimeFormatter.ofPattern(pattern))
        val notification = NotificationCompat.Builder(context, PRE_ALARM_CHANNEL_ID)
            .setSmallIcon(com.fehmicitiloglu.dailyalarm.R.drawable.ic_alarm_notification)
            .setContentTitle("Upcoming: ${alarm.title.ifBlank { "Alarm" }}")
            .setContentText("In $minutesUntil minutes ($time)")
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setAutoCancel(true)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Skip today", actionIntent(alarm.id, AlarmActionReceiver.ACTION_SKIP_TODAY))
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
