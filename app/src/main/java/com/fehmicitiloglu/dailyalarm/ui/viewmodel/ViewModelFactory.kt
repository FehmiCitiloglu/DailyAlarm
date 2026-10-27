package com.fehmicitiloglu.dailyalarm.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.fehmicitiloglu.dailyalarm.data.database.AlarmDatabase
import com.fehmicitiloglu.dailyalarm.data.repository.AlarmRepositoryImpl
import com.fehmicitiloglu.dailyalarm.data.repository.SettingsRepository
import com.fehmicitiloglu.dailyalarm.scheduler.AlarmSchedulerImpl

class AppViewModelFactory(
    private val context: Context,
    private val alarmId: Long? = null
) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        val appContext = context.applicationContext
        val db = AlarmDatabase.getInstance(appContext)
        val alarmRepository = AlarmRepositoryImpl(
            db.alarmDao(),
            db.alarmExceptionDao(),
            db.alarmPauseDao(),
            db.alarmHistoryDao()
        )
        val settingsRepository = SettingsRepository(appContext)
        val alarmScheduler = AlarmSchedulerImpl(appContext, alarmRepository)

        return when {
            modelClass.isAssignableFrom(AlarmsViewModel::class.java) -> {
                AlarmsViewModel(alarmRepository, settingsRepository, alarmScheduler) as T
            }
            modelClass.isAssignableFrom(AddEditAlarmViewModel::class.java) -> {
                AddEditAlarmViewModel(alarmId, alarmRepository, settingsRepository, alarmScheduler) as T
            }
            modelClass.isAssignableFrom(UpcomingTimelineViewModel::class.java) -> {
                UpcomingTimelineViewModel(alarmRepository, settingsRepository, alarmScheduler) as T
            }
            modelClass.isAssignableFrom(SettingsViewModel::class.java) -> {
                SettingsViewModel(settingsRepository) as T
            }
            else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
