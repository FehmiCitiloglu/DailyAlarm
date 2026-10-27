package com.fehmicitiloglu.dailyalarm.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.fehmicitiloglu.dailyalarm.data.database.AlarmDatabase
import com.fehmicitiloglu.dailyalarm.data.repository.AlarmRepositoryImpl
import com.fehmicitiloglu.dailyalarm.domain.model.AlarmHistory
import com.fehmicitiloglu.dailyalarm.domain.model.HistoryStatus
import com.fehmicitiloglu.dailyalarm.notification.AlarmNotificationHelper
import com.fehmicitiloglu.dailyalarm.scheduler.AlarmSchedulerImpl
import com.fehmicitiloglu.dailyalarm.service.AlarmRingtoneService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class AlarmActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val alarmId = intent.getLongExtra(EXTRA_ALARM_ID, -1L)
        val action = intent.action
        if (alarmId <= 0 || action !in setOf(ACTION_SNOOZE, ACTION_DISMISS, ACTION_SKIP_TODAY)) return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val db = AlarmDatabase.getInstance(context)
                val repository = AlarmRepositoryImpl(db.alarmDao(), db.alarmExceptionDao(), db.alarmPauseDao(), db.alarmHistoryDao())
                val scheduler = AlarmSchedulerImpl(context, repository)
                val alarm = repository.getAlarmById(alarmId)
                if (alarm == null) {
                    scheduler.cancelAlarm(alarmId)
                    return@launch
                }
                when (action) {
                    ACTION_SNOOZE -> {
                        if (!alarm.enabled) return@launch
                        // Schedule first: if access was revoked, leave the ringing alarm audible.
                        scheduler.scheduleSnooze(alarmId, alarm.snoozeDurationMinutes)
                        repository.addHistory(AlarmHistory(alarmId = alarmId, status = HistoryStatus.SNOOZED))
                    }
                    ACTION_DISMISS -> {
                        scheduler.cancelSnooze(alarmId)
                        if (alarm.repeatDays.isEmpty()) repository.toggleAlarm(alarmId, false)
                        scheduler.scheduleAlarm(alarmId)
                        repository.addHistory(AlarmHistory(alarmId = alarmId, status = HistoryStatus.DISMISSED))
                    }
                    ACTION_SKIP_TODAY -> {
                        scheduler.cancelSnooze(alarmId)
                        repository.skipToday(alarmId)
                        scheduler.scheduleAlarm(alarmId)
                    }
                }
                AlarmRingtoneService.stop(context, alarmId)
                AlarmNotificationHelper(context).cancelNotification(alarmId)
            } catch (e: Exception) {
                Log.e(TAG, "Error handling alarm action $action for $alarmId", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val TAG = "AlarmActionReceiver"
        const val ACTION_SNOOZE = "com.fehmicitiloglu.dailyalarm.ACTION_SNOOZE"
        const val ACTION_DISMISS = "com.fehmicitiloglu.dailyalarm.ACTION_DISMISS"
        const val ACTION_SKIP_TODAY = "com.fehmicitiloglu.dailyalarm.ACTION_SKIP_TODAY"
        const val EXTRA_ALARM_ID = "extra_alarm_id"
    }
}
