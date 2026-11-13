package com.fehmicitiloglu.dailyalarm.data.repository

import androidx.annotation.StringRes
import com.fehmicitiloglu.dailyalarm.R
import com.fehmicitiloglu.dailyalarm.data.dao.AlarmDao
import com.fehmicitiloglu.dailyalarm.data.dao.AlarmExceptionDao
import com.fehmicitiloglu.dailyalarm.data.dao.AlarmHistoryDao
import com.fehmicitiloglu.dailyalarm.data.dao.AlarmPauseDao
import com.fehmicitiloglu.dailyalarm.domain.calculator.NextAlarmCalculator
import com.fehmicitiloglu.dailyalarm.domain.model.Alarm
import com.fehmicitiloglu.dailyalarm.domain.model.AlarmException
import com.fehmicitiloglu.dailyalarm.domain.model.AlarmHistory
import com.fehmicitiloglu.dailyalarm.domain.model.AlarmPause
import com.fehmicitiloglu.dailyalarm.domain.model.AlarmWithDetails
import com.fehmicitiloglu.dailyalarm.domain.model.ExceptionType
import com.fehmicitiloglu.dailyalarm.domain.repository.AlarmRepository
import kotlinx.coroutines.flow.Flow
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime

class AlarmValidationException(
    @param:StringRes val messageResId: Int,
    message: String
) : IllegalArgumentException(message)

class AlarmRepositoryImpl(
    private val alarmDao: AlarmDao,
    private val alarmExceptionDao: AlarmExceptionDao,
    private val alarmPauseDao: AlarmPauseDao,
    private val alarmHistoryDao: AlarmHistoryDao,
    private val clock: Clock = Clock.systemDefaultZone()
) : AlarmRepository {

    override fun getAllAlarms(): Flow<List<Alarm>> {
        return alarmDao.getAllAlarms()
    }

    override fun getAlarmsWithDetails(): Flow<List<AlarmWithDetails>> {
        return alarmDao.getAlarmsWithDetails()
    }

    override fun getAlarmWithDetails(alarmId: Long): Flow<AlarmWithDetails?> {
        return alarmDao.getAlarmWithDetailsById(alarmId)
    }

    override suspend fun getAlarmById(alarmId: Long): Alarm? {
        return alarmDao.getAlarmById(alarmId)
    }

    override suspend fun insertAlarm(alarm: Alarm): Long {
        return alarmDao.insertAlarm(prepareForSave(alarm))
    }

    override suspend fun updateAlarm(alarm: Alarm) {
        val existing = alarmDao.getAlarmById(alarm.id) ?: return
        alarmDao.updateAlarm(prepareForSave(alarm.copy(createdAt = existing.createdAt)))
    }

    override suspend fun deleteAlarm(alarmId: Long) {
        alarmDao.deleteAlarmById(alarmId)
    }

    override suspend fun toggleAlarm(alarmId: Long, enabled: Boolean) {
        val alarm = alarmDao.getAlarmById(alarmId) ?: return
        if (enabled && !alarm.enabled && alarm.isOneShot) {
            alarmDao.updateAlarm(prepareForSave(alarm.copy(enabled = true)))
        } else {
            alarmDao.toggleAlarm(alarmId, enabled, clock.millis())
        }
    }

    override suspend fun skipToday(alarmId: Long) {
        skipOccurrence(alarmId, LocalDate.now(clock))
    }

    override suspend fun skipOccurrence(alarmId: Long, date: LocalDate) {
        if (alarmDao.getAlarmById(alarmId) == null) return
        alarmExceptionDao.insertException(
            AlarmException(
                alarmId = alarmId,
                date = date,
                type = ExceptionType.SKIPPED
            )
        )
    }

    override suspend fun skipNextOccurrence(alarmId: Long) {
        val nextOccurrence = getNextOccurrence(alarmId, LocalDateTime.now(clock))
        if (nextOccurrence != null) {
            skipOccurrence(alarmId, nextOccurrence.toLocalDate())
        }
    }

    override suspend fun undoSkip(alarmId: Long, date: LocalDate) {
        alarmExceptionDao.deleteException(alarmId, date)
    }

    override suspend fun pauseUntil(alarmId: Long, endDate: LocalDate, reason: String?) {
        val startDate = LocalDate.now(clock)
        if (endDate.isBefore(startDate)) {
            throw AlarmValidationException(R.string.error_pause_past_date, "Pause end date must be today or later")
        }
        if (alarmDao.getAlarmById(alarmId) == null) return
        alarmPauseDao.insertPause(
            AlarmPause(
                alarmId = alarmId,
                startDate = startDate,
                endDate = endDate,
                reason = reason
            )
        )
    }

    override suspend fun clearPauses(alarmId: Long) {
        alarmPauseDao.clearPausesForAlarm(alarmId)
    }

    override suspend fun addHistory(history: AlarmHistory): Long {
        return alarmHistoryDao.insertHistory(history)
    }

    override fun getHistoryForAlarm(alarmId: Long): Flow<List<AlarmHistory>> {
        return alarmHistoryDao.getHistoryForAlarm(alarmId)
    }

    override fun getRecentHistory(limit: Int): Flow<List<AlarmHistory>> {
        return alarmHistoryDao.getRecentHistory(limit)
    }

    override suspend fun getNextOccurrence(alarmId: Long, fromDateTime: LocalDateTime): LocalDateTime? {
        val alarm = alarmDao.getAlarmById(alarmId) ?: return null
        val exceptions = alarmExceptionDao.getExceptionsListForAlarm(alarmId)
        val pauses = alarmPauseDao.getPausesListForAlarm(alarmId)
        return NextAlarmCalculator.getNextOccurrence(alarm, fromDateTime, exceptions, pauses)
    }

    private fun prepareForSave(alarm: Alarm): Alarm {
        val now = LocalDateTime.now(clock)
        if (alarm.isInterval) {
            if (alarm.intervalMinutes !in 1..10080) {
                throw AlarmValidationException(R.string.error_interval_range, "Choose an interval between 1 minute and 7 days")
            }
            if (alarm.quietHours.any { it.start == it.end }) {
                throw AlarmValidationException(R.string.error_quiet_hours_same, "Quiet hours must have different start and end times")
            }
            if ((0 until 1440).none { minute ->
                    alarm.quietHours.none { it.contains(java.time.LocalTime.of(minute / 60, minute % 60)) }
                }
            ) {
                throw AlarmValidationException(R.string.error_quiet_hours_full_day, "Quiet hours cannot cover the entire day")
            }
            return alarm.copy(
                oneShotDate = null, repeatDays = emptySet(),
                intervalAnchorMillis = alarm.intervalAnchorMillis ?: clock.millis(), updatedAt = clock.millis()
            )
        }
        val oneShotDate = if (alarm.isOneShot) {
            if (now.toLocalTime().isBefore(alarm.time)) now.toLocalDate()
            else now.toLocalDate().plusDays(1)
        } else null
        return alarm.copy(oneShotDate = oneShotDate, intervalAnchorMillis = null, quietHours = emptyList(), updatedAt = clock.millis())
    }
}
