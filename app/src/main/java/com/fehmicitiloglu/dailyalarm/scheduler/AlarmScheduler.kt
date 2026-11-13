package com.fehmicitiloglu.dailyalarm.scheduler

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.util.Log
import com.fehmicitiloglu.dailyalarm.MainActivity
import com.fehmicitiloglu.dailyalarm.data.database.AlarmDatabase
import com.fehmicitiloglu.dailyalarm.data.repository.AlarmRepositoryImpl
import com.fehmicitiloglu.dailyalarm.domain.model.AlarmWithDetails
import com.fehmicitiloglu.dailyalarm.domain.repository.AlarmRepository
import com.fehmicitiloglu.dailyalarm.receiver.AlarmReceiver
import com.fehmicitiloglu.dailyalarm.service.AlarmRingtoneService
import com.fehmicitiloglu.dailyalarm.notification.AlarmNotificationHelper
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.LocalDateTime
import java.time.ZoneId

interface AlarmScheduler {
    suspend fun scheduleAlarm(alarmId: Long)
    suspend fun scheduleAlarm(alarmWithDetails: AlarmWithDetails)
    suspend fun scheduleNextOccurrence(alarmId: Long)
    fun scheduleSnooze(alarmId: Long, snoozeDurationMinutes: Int)
    fun cancelAlarm(alarmId: Long)
    suspend fun rescheduleAllAlarms()
}

class AlarmSchedulerImpl(
    private val context: Context,
    private val repository: AlarmRepository = run {
        val db = AlarmDatabase.getInstance(context)
        AlarmRepositoryImpl(db.alarmDao(), db.alarmExceptionDao(), db.alarmPauseDao(), db.alarmHistoryDao())
    }
) : AlarmScheduler {
    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    private val snoozes = context.getSharedPreferences("pending_snoozes", Context.MODE_PRIVATE)
    private val occurrences = context.getSharedPreferences("triggered_occurrences", Context.MODE_PRIVATE)

    override suspend fun scheduleAlarm(alarmId: Long) {
        val details = repository.getAlarmWithDetails(alarmId).first()
        if (details == null) cancelAlarm(alarmId) else scheduleAlarm(details)
    }

    override suspend fun scheduleAlarm(alarmWithDetails: AlarmWithDetails) {
        val alarm = alarmWithDetails.alarm
        if (!alarm.enabled) {
            cancelAlarm(alarm.id)
            return
        }
        if (alarm.isInterval) {
            val next = com.fehmicitiloglu.dailyalarm.domain.calculator.IntervalAlarmCalculator.nextInstant(
                alarm, Instant.now(), ZoneId.systemDefault(), alarmWithDetails.exceptions, alarmWithDetails.pauses
            )
            if (next == null) cancelPendingIntent(alarm.id, snooze = false)
            else setAlarm(alarm.id, next.toEpochMilli(), snooze = false)
            return
        }
        val now = LocalDateTime.now()
        val zone = ZoneId.systemDefault()
        val nowMillis = System.currentTimeMillis()
        // Also examine the preceding local hours: during a DST gap/overlap a local
        // time earlier than the wall clock can still resolve to a future instant.
        val candidates = listOfNotNull(
            repository.getNextOccurrence(alarm.id, now),
            repository.getNextOccurrence(alarm.id, now.minusHours(3)),
            repository.getNextOccurrence(alarm.id, now.toLocalDate().plusDays(1).atStartOfDay().minusNanos(1))
        )
        val consumed = occurrences.getString(alarm.id.toString(), null)?.let {
            runCatching { LocalDateTime.parse(it) }.getOrNull()
        }
        val triggerAtMillis = AlarmTimeResolver.nextTriggerMillis(candidates, zone, Instant.ofEpochMilli(nowMillis), consumed)
        if (triggerAtMillis == null) {
            // A one-shot alarm may still have a pending snooze after its original time.
            cancelPendingIntent(alarm.id, snooze = false)
            return
        }
        setAlarm(alarm.id, triggerAtMillis, snooze = false)
    }

    override suspend fun scheduleNextOccurrence(alarmId: Long) = scheduleAlarm(alarmId)

    override fun scheduleSnooze(alarmId: Long, snoozeDurationMinutes: Int) {
        val trigger = System.currentTimeMillis() + snoozeDurationMinutes.coerceIn(1, 60) * 60_000L
        setAlarm(alarmId, trigger, snooze = true)
        // Commit before completing the action broadcast so reboot cannot lose the snooze.
        snoozes.edit().putLong(alarmId.toString(), trigger).commit()
    }

    fun cancelSnooze(alarmId: Long) {
        cancelPendingIntent(alarmId, snooze = true)
        snoozes.edit().remove(alarmId.toString()).commit()
    }

    fun consumeSnooze(alarmId: Long) {
        snoozes.edit().remove(alarmId.toString()).commit()
    }

    /** Once per local date/time, including both offsets of a daylight-saving overlap. */
    fun claimOccurrence(alarmId: Long, time: LocalTime, date: LocalDate = LocalDate.now()): Boolean = synchronized(OCCURRENCE_LOCK) {
        val key = occurrenceKey(date, time)
        if (occurrences.getString(alarmId.toString(), null) == key) false
        else {
            occurrences.edit().putString(alarmId.toString(), key).commit()
            true
        }
    }

    private fun occurrenceKey(date: LocalDate, time: LocalTime) = date.atTime(time).toString()

    fun claimIntervalOccurrence(alarmId: Long, triggerAt: Long): Boolean = synchronized(OCCURRENCE_LOCK) {
        val key = "interval:$triggerAt"
        if (occurrences.getString(alarmId.toString(), null) == key) false else {
            occurrences.edit().putString(alarmId.toString(), key).commit()
            true
        }
    }

    override fun cancelAlarm(alarmId: Long) {
        cancelPendingIntent(alarmId, snooze = false)
        cancelSnooze(alarmId)
        AlarmRingtoneService.stop(context, alarmId)
        AlarmNotificationHelper(context).cancelNotification(alarmId)
    }

    private fun triggerIntent(alarmId: Long, snooze: Boolean) = Intent(context, AlarmReceiver::class.java).apply {
        action = if (snooze) AlarmReceiver.ACTION_TRIGGER_SNOOZE else AlarmReceiver.ACTION_TRIGGER_ALARM
        // Extras are not part of PendingIntent identity. A URI keeps every Long ID distinct.
        data = Uri.parse("dailyalarm://alarm/$alarmId/${if (snooze) "snooze" else "scheduled"}")
        putExtra(AlarmReceiver.EXTRA_ALARM_ID, alarmId)
    }

    private fun setAlarm(alarmId: Long, triggerAtMillis: Long, snooze: Boolean) {
        val pendingIntent = PendingIntent.getBroadcast(
            context, 0, triggerIntent(alarmId, snooze).putExtra(AlarmReceiver.EXTRA_TRIGGER_AT, triggerAtMillis),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val showPendingIntent = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).setData(Uri.parse("dailyalarm://alarm/$alarmId")),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        try {
            check(Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()) {
                "Exact alarm access is required. Enable Alarms & reminders in Android settings."
            }
            alarmManager.setAlarmClock(AlarmManager.AlarmClockInfo(triggerAtMillis, showPendingIntent), pendingIntent)
            // Remove alarms created by older versions using truncated/offset request codes.
            cancelLegacyPendingIntent(alarmId, snooze)
        } catch (e: SecurityException) {
            pendingIntent.cancel()
            Log.e(TAG, "Exact alarm access was revoked for $alarmId", e)
            throw IllegalStateException("Exact alarm access is required to ring on time.", e)
        }
    }

    private fun cancelPendingIntent(alarmId: Long, snooze: Boolean) {
        PendingIntent.getBroadcast(
            context, 0, triggerIntent(alarmId, snooze),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )?.let {
            alarmManager.cancel(it)
            it.cancel()
        }
        cancelLegacyPendingIntent(alarmId, snooze)
    }

    private fun cancelLegacyPendingIntent(alarmId: Long, snooze: Boolean) {
        val intent = triggerIntent(alarmId, snooze).setData(null)
        val requestCode = (alarmId + if (snooze) 100_000L else 0L).toInt()
        PendingIntent.getBroadcast(
            context, requestCode, intent, PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )?.let {
            alarmManager.cancel(it)
            it.cancel()
        }
    }

    override suspend fun rescheduleAllAlarms() {
        val details = repository.getAlarmsWithDetails().first()
        val ids = details.map { it.alarm.id.toString() }.toSet()
        snoozes.all.keys.filterNot(ids::contains).forEach { snoozes.edit().remove(it).commit() }
        occurrences.all.keys.filterNot(ids::contains).forEach { occurrences.edit().remove(it).commit() }
        for (alarm in details) {
            try {
                scheduleAlarm(alarm)
                if (alarm.alarm.enabled) {
                    val snoozeAt = snoozes.getLong(alarm.alarm.id.toString(), 0L)
                    val hasPendingSnooze = snoozeAt > System.currentTimeMillis()
                    if (hasPendingSnooze) {
                        setAlarm(alarm.alarm.id, snoozeAt, snooze = true)
                    } else if (snoozeAt != 0L) {
                        cancelSnooze(alarm.alarm.id)
                    }
                    val isRinging = alarm.alarm.id in AlarmRingtoneService.activeAlarmIds.value
                    val oneShotDue = alarm.alarm.oneShotDate?.atTime(alarm.alarm.time)
                    if (alarm.alarm.isOneShot && !hasPendingSnooze && !isRinging &&
                        oneShotDue != null && !LocalDateTime.now().isBefore(oneShotDue)
                    ) {
                        repository.toggleAlarm(alarm.alarm.id, false)
                        cancelPendingIntent(alarm.alarm.id, snooze = false)
                    }
                }
            } catch (e: IllegalStateException) {
                Log.e(TAG, "Could not restore alarm ${alarm.alarm.id}", e)
            }
        }
    }

    companion object {
        private const val TAG = "AlarmScheduler"
        private val OCCURRENCE_LOCK = Any()
    }
}
