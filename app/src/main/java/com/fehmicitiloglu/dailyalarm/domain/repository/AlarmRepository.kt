package com.fehmicitiloglu.dailyalarm.domain.repository

import com.fehmicitiloglu.dailyalarm.domain.model.Alarm
import com.fehmicitiloglu.dailyalarm.domain.model.AlarmHistory
import com.fehmicitiloglu.dailyalarm.domain.model.AlarmWithDetails
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate
import java.time.LocalDateTime

interface AlarmRepository {
    fun getAllAlarms(): Flow<List<Alarm>>
    fun getAlarmsWithDetails(): Flow<List<AlarmWithDetails>>
    fun getAlarmWithDetails(alarmId: Long): Flow<AlarmWithDetails?>
    suspend fun getAlarmById(alarmId: Long): Alarm?
    suspend fun insertAlarm(alarm: Alarm): Long
    suspend fun updateAlarm(alarm: Alarm)
    suspend fun deleteAlarm(alarmId: Long)
    suspend fun toggleAlarm(alarmId: Long, enabled: Boolean)

    suspend fun skipToday(alarmId: Long)
    suspend fun skipOccurrence(alarmId: Long, date: LocalDate)
    suspend fun skipNextOccurrence(alarmId: Long)
    suspend fun undoSkip(alarmId: Long, date: LocalDate)
    suspend fun pauseUntil(alarmId: Long, endDate: LocalDate, reason: String? = null)
    suspend fun clearPauses(alarmId: Long)

    suspend fun addHistory(history: AlarmHistory): Long
    fun getHistoryForAlarm(alarmId: Long): Flow<List<AlarmHistory>>
    fun getRecentHistory(limit: Int = 50): Flow<List<AlarmHistory>>

    suspend fun getNextOccurrence(alarmId: Long, fromDateTime: LocalDateTime = LocalDateTime.now()): LocalDateTime?
}
