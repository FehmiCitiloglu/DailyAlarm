package com.fehmicitiloglu.dailyalarm.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.fehmicitiloglu.dailyalarm.data.database.AlarmDatabase
import com.fehmicitiloglu.dailyalarm.data.repository.AlarmRepositoryImpl
import com.fehmicitiloglu.dailyalarm.scheduler.AlarmSchedulerImpl
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class TimezoneReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action == Intent.ACTION_TIMEZONE_CHANGED ||
            action == Intent.ACTION_TIME_CHANGED ||
            action == Intent.ACTION_DATE_CHANGED
        ) {
            Log.d(TAG, "Time/Timezone/Date changed ($action). Recalculating and rescheduling alarms...")
            val pendingResult = goAsync()

            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val db = AlarmDatabase.getInstance(context)
                    val repository = AlarmRepositoryImpl(
                        db.alarmDao(),
                        db.alarmExceptionDao(),
                        db.alarmPauseDao(),
                        db.alarmHistoryDao()
                    )
                    val scheduler = AlarmSchedulerImpl(context, repository)
                    scheduler.rescheduleAllAlarms()
                    Log.d(TAG, "Successfully rescheduled all alarms after timezone/time change.")
                } catch (e: Exception) {
                    Log.e(TAG, "Error rescheduling alarms after time change", e)
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }

    companion object {
        private const val TAG = "TimezoneReceiver"
    }
}
