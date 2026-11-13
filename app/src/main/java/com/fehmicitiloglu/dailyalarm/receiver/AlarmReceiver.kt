package com.fehmicitiloglu.dailyalarm.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.fehmicitiloglu.dailyalarm.data.database.AlarmDatabase
import com.fehmicitiloglu.dailyalarm.data.repository.AlarmRepositoryImpl
import com.fehmicitiloglu.dailyalarm.domain.model.AlarmHistory
import com.fehmicitiloglu.dailyalarm.domain.model.HistoryStatus
import com.fehmicitiloglu.dailyalarm.scheduler.AlarmSchedulerImpl
import com.fehmicitiloglu.dailyalarm.service.AlarmRingtoneService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val alarmId = intent.getLongExtra(EXTRA_ALARM_ID, -1L)
        val action = intent.action
        if (alarmId <= 0 || action !in setOf(ACTION_TRIGGER_ALARM, ACTION_TRIGGER_SNOOZE)) return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val db = AlarmDatabase.getInstance(context)
                val repository = AlarmRepositoryImpl(db.alarmDao(), db.alarmExceptionDao(), db.alarmPauseDao(), db.alarmHistoryDao())
                val scheduler = AlarmSchedulerImpl(context, repository)
                val alarm = repository.getAlarmById(alarmId)
                if (alarm == null || !alarm.enabled) {
                    scheduler.cancelAlarm(alarmId)
                    return@launch
                }
                if (action == ACTION_TRIGGER_SNOOZE) scheduler.consumeSnooze(alarmId)
                val triggerAt = intent.getLongExtra(EXTRA_TRIGGER_AT, -1L)
                val scheduledLocal = if (action == ACTION_TRIGGER_ALARM && triggerAt > 0L) {
                    Instant.ofEpochMilli(triggerAt).atZone(ZoneId.systemDefault()).toLocalDateTime()
                } else null
                val occurrenceDate = scheduledLocal?.toLocalDate() ?: LocalDate.now()
                val quietCheckTime = scheduledLocal?.toLocalTime() ?: LocalTime.now()
                val isSkipped = db.alarmExceptionDao().getExceptionsListForAlarm(alarmId).any { it.date == occurrenceDate }
                val isPaused = db.alarmPauseDao().getPausesListForAlarm(alarmId).any {
                    !occurrenceDate.isBefore(it.startDate) && !occurrenceDate.isAfter(it.endDate)
                }
                val isQuiet = alarm.isInterval && alarm.quietHours.any { it.contains(quietCheckTime) }
                if (isSkipped || isPaused || isQuiet) {
                    repository.addHistory(AlarmHistory(alarmId = alarmId, status = HistoryStatus.SKIPPED))
                    scheduler.scheduleAlarm(alarmId)
                    return@launch
                }
                val claimed = action != ACTION_TRIGGER_ALARM || if (alarm.isInterval) {
                    scheduler.claimIntervalOccurrence(
                        alarmId,
                        if (triggerAt > 0L) triggerAt else System.currentTimeMillis()
                    )
                } else scheduler.claimOccurrence(alarmId, alarm.time, occurrenceDate)
                if (!claimed) {
                    scheduler.scheduleNextOccurrence(alarmId)
                    return@launch
                }
                // The service's full-screen notification is the supported background launch path.
                // Starting an Activity directly from this receiver is blocked on modern Android.
                AlarmRingtoneService.start(context, if (alarm.isInterval) alarm.copy(time = java.time.LocalTime.now()) else alarm)
                repository.addHistory(AlarmHistory(alarmId = alarmId, status = HistoryStatus.TRIGGERED))
                if (action == ACTION_TRIGGER_ALARM && !alarm.isOneShot) {
                    scheduler.scheduleNextOccurrence(alarmId)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error handling alarm $alarmId", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val TAG = "AlarmReceiver"
        const val ACTION_TRIGGER_ALARM = "com.fehmicitiloglu.dailyalarm.TRIGGER_ALARM"
        const val ACTION_TRIGGER_SNOOZE = "com.fehmicitiloglu.dailyalarm.TRIGGER_SNOOZE"
        const val EXTRA_ALARM_ID = "extra_alarm_id"
        const val EXTRA_TRIGGER_AT = "extra_trigger_at"
    }
}
