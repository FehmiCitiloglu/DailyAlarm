package com.fehmicitiloglu.dailyalarm.data.repository

import com.fehmicitiloglu.dailyalarm.data.dao.AlarmDao
import com.fehmicitiloglu.dailyalarm.data.dao.AlarmExceptionDao
import com.fehmicitiloglu.dailyalarm.data.dao.AlarmHistoryDao
import com.fehmicitiloglu.dailyalarm.data.dao.AlarmPauseDao
import com.fehmicitiloglu.dailyalarm.domain.model.Alarm
import com.fehmicitiloglu.dailyalarm.domain.model.AlarmException
import com.fehmicitiloglu.dailyalarm.domain.model.AlarmHistory
import com.fehmicitiloglu.dailyalarm.domain.model.AlarmPause
import com.fehmicitiloglu.dailyalarm.domain.model.AlarmWithDetails
import com.fehmicitiloglu.dailyalarm.domain.model.ExceptionType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Clock
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.LocalTime

class AlarmRepositoryImplTest {

    private val alarms = mutableMapOf<Long, Alarm>()
    private val exceptions = mutableListOf<AlarmException>()
    private val pauses = mutableListOf<AlarmPause>()
    private val histories = mutableListOf<AlarmHistory>()

    private var alarmIdCounter = 1L
    private var exceptionIdCounter = 1L
    private var pauseIdCounter = 1L
    private var historyIdCounter = 1L

    private val clock = Clock.fixed(Instant.parse("2026-10-27T06:00:00Z"), ZoneId.of("Europe/Istanbul"))
    private val today = LocalDate.now(clock)
    private lateinit var repository: AlarmRepositoryImpl

    private val fakeAlarmDao = object : AlarmDao {
        override fun getAllAlarms(): Flow<List<Alarm>> = flowOf(alarms.values.toList())
        override fun getAlarmsWithDetails(): Flow<List<AlarmWithDetails>> = flowOf(emptyList())
        override fun getAlarmWithDetailsById(id: Long): Flow<AlarmWithDetails?> = flowOf(null)
        override suspend fun getAlarmById(id: Long): Alarm? = alarms[id]
        override suspend fun insertAlarm(alarm: Alarm): Long {
            val id = if (alarm.id == 0L) alarmIdCounter++ else alarm.id
            val newAlarm = alarm.copy(id = id)
            alarms[id] = newAlarm
            return id
        }
        override suspend fun updateAlarm(alarm: Alarm) {
            alarms[alarm.id] = alarm
        }
        override suspend fun deleteAlarm(alarm: Alarm) {
            alarms.remove(alarm.id)
        }
        override suspend fun deleteAlarmById(id: Long) {
            alarms.remove(id)
        }
        override suspend fun toggleAlarm(id: Long, enabled: Boolean, updatedAt: Long) {
            alarms[id]?.let {
                alarms[id] = it.copy(enabled = enabled, updatedAt = updatedAt)
            }
        }
    }

    private val fakeExceptionDao = object : AlarmExceptionDao {
        override suspend fun insertException(exception: AlarmException): Long {
            val id = if (exception.id == 0L) exceptionIdCounter++ else exception.id
            val newExp = exception.copy(id = id)
            exceptions.removeAll { it.alarmId == newExp.alarmId && it.date == newExp.date }
            exceptions.add(newExp)
            return id
        }
        override suspend fun deleteException(alarmId: Long, date: LocalDate) {
            exceptions.removeAll { it.alarmId == alarmId && it.date == date }
        }
        override fun getExceptionsForAlarm(alarmId: Long): Flow<List<AlarmException>> =
            flowOf(exceptions.filter { it.alarmId == alarmId })
        override suspend fun getExceptionForDate(alarmId: Long, date: LocalDate): AlarmException? =
            exceptions.firstOrNull { it.alarmId == alarmId && it.date == date }
        override suspend fun getExceptionsListForAlarm(alarmId: Long): List<AlarmException> =
            exceptions.filter { it.alarmId == alarmId }
    }

    private val fakePauseDao = object : AlarmPauseDao {
        override suspend fun insertPause(pause: AlarmPause): Long {
            val id = if (pause.id == 0L) pauseIdCounter++ else pause.id
            val newPause = pause.copy(id = id)
            pauses.add(newPause)
            return id
        }
        override suspend fun deletePause(pauseId: Long) {
            pauses.removeAll { it.id == pauseId }
        }
        override suspend fun clearPausesForAlarm(alarmId: Long) {
            pauses.removeAll { it.alarmId == alarmId }
        }
        override fun getPausesForAlarm(alarmId: Long): Flow<List<AlarmPause>> =
            flowOf(pauses.filter { it.alarmId == alarmId })
        override suspend fun getPausesListForAlarm(alarmId: Long): List<AlarmPause> =
            pauses.filter { it.alarmId == alarmId }
    }

    private val fakeHistoryDao = object : AlarmHistoryDao {
        override suspend fun insertHistory(history: AlarmHistory): Long {
            val id = if (history.id == 0L) historyIdCounter++ else history.id
            val newHist = history.copy(id = id)
            histories.add(newHist)
            return id
        }
        override fun getHistoryForAlarm(alarmId: Long): Flow<List<AlarmHistory>> =
            flowOf(histories.filter { it.alarmId == alarmId })
        override fun getRecentHistory(limit: Int): Flow<List<AlarmHistory>> =
            flowOf(histories.take(limit))
    }

    @Before
    fun setup() {
        alarms.clear()
        exceptions.clear()
        pauses.clear()
        histories.clear()
        repository = AlarmRepositoryImpl(
            fakeAlarmDao,
            fakeExceptionDao,
            fakePauseDao,
            fakeHistoryDao,
            clock
        )
    }

    @Test
    fun `test toggleAlarm updates enabled status`() = runTest {
        val alarm = Alarm(id = 1, title = "Test", time = LocalTime.of(8, 0), enabled = true)
        repository.insertAlarm(alarm)

        repository.toggleAlarm(1, false)

        val updated = repository.getAlarmById(1)
        assertNotNull(updated)
        assertFalse(updated!!.enabled)
    }

    @Test
    fun `test skipToday adds exception and keeps alarm enabled`() = runTest {
        val alarm = Alarm(id = 1, title = "Test", time = LocalTime.of(8, 0), enabled = true)
        repository.insertAlarm(alarm)

        repository.skipToday(1)

        val updated = repository.getAlarmById(1)
        assertTrue(updated!!.enabled)
        assertEquals(1, exceptions.size)
        assertEquals(1L, exceptions[0].alarmId)
        assertEquals(LocalDate.now(clock), exceptions[0].date)
        assertEquals(ExceptionType.SKIPPED, exceptions[0].type)
    }

    @Test
    fun `test undoSkip removes exception`() = runTest {
        val today = LocalDate.now(clock)
        val alarm = Alarm(id = 1, title = "Test", time = LocalTime.of(8, 0), enabled = true)
        repository.insertAlarm(alarm)
        repository.skipToday(1)
        assertEquals(1, exceptions.size)

        repository.undoSkip(1, today)

        assertTrue(exceptions.isEmpty())
    }

    @Test
    fun `test pauseUntil creates pause entry`() = runTest {
        val alarm = Alarm(id = 1, title = "Test", time = LocalTime.of(8, 0), enabled = true)
        repository.insertAlarm(alarm)

        val endDate = LocalDate.now(clock).plusDays(5)
        repository.pauseUntil(1, endDate, "Vacation")

        assertEquals(1, pauses.size)
        assertEquals(endDate, pauses[0].endDate)
        assertEquals("Vacation", pauses[0].reason)
    }

    @Test
    fun `future skip uses the requested date and is idempotent`() = runTest {
        repository.insertAlarm(Alarm(id = 1, time = LocalTime.of(10, 0), repeatDays = DayOfWeek.entries.toSet()))
        val futureDate = today.plusDays(3)
        repository.skipOccurrence(1, futureDate)
        repository.skipOccurrence(1, futureDate)
        assertEquals(1, exceptions.size)
        assertEquals(futureDate, exceptions.single().date)
        assertTrue(repository.getAlarmById(1)!!.enabled)
    }

    @Test
    fun `single use save anchors today or tomorrow based on time`() = runTest {
        repository.insertAlarm(Alarm(id = 1, time = LocalTime.of(10, 0)))
        repository.insertAlarm(Alarm(id = 2, time = LocalTime.of(8, 0)))
        assertEquals(today, repository.getAlarmById(1)!!.oneShotDate)
        assertEquals(today.plusDays(1), repository.getAlarmById(2)!!.oneShotDate)
        assertEquals(today.atTime(10, 0), repository.getNextOccurrence(1, today.atTime(9, 0)))
        assertEquals(null, repository.getNextOccurrence(1, today.atTime(11, 0)))
    }

    @Test
    fun `reenabling a single use alarm resets its old due date`() = runTest {
        alarms[1] = Alarm(id = 1, time = LocalTime.of(10, 0), enabled = false, oneShotDate = today.minusDays(2))
        repository.toggleAlarm(1, true)
        assertEquals(today, repository.getAlarmById(1)!!.oneShotDate)
        assertTrue(repository.getAlarmById(1)!!.enabled)
    }

    @Test
    fun `editing preserves creation metadata and removes single use date for recurrence`() = runTest {
        repository.insertAlarm(Alarm(id = 1, time = LocalTime.of(10, 0), createdAt = 123L))
        repository.updateAlarm(Alarm(id = 1, time = LocalTime.of(11, 0), repeatDays = DayOfWeek.entries.toSet()))
        val updated = repository.getAlarmById(1)!!
        assertEquals(123L, updated.createdAt)
        assertEquals(clock.millis(), updated.updatedAt)
        assertEquals(null, updated.oneShotDate)
    }

    @Test
    fun `skip next uses tomorrow when todays alarm already passed`() = runTest {
        repository.insertAlarm(Alarm(id = 1, time = LocalTime.of(8, 0), repeatDays = DayOfWeek.entries.toSet()))
        repository.skipNextOccurrence(1)
        assertEquals(today.plusDays(1), exceptions.single().date)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `pause ending in the past is rejected`() = runTest {
        repository.insertAlarm(Alarm(id = 1, time = LocalTime.of(10, 0)))
        repository.pauseUntil(1, today.minusDays(1))
    }

    @Test
    fun `skip deleted alarm does not create an orphan exception`() = runTest {
        repository.skipOccurrence(42, today)
        assertTrue(exceptions.isEmpty())
    }

    @Test
    fun `interval save persists anchor and never creates extra clock alarm`() = runTest {
        val id = repository.insertAlarm(Alarm(time = LocalTime.NOON, intervalMinutes = 180))
        assertEquals(1, alarms.size)
        val saved = repository.getAlarmById(id)!!
        assertEquals(clock.millis(), saved.intervalAnchorMillis)
        assertEquals(null, saved.oneShotDate)
        assertFalse(saved.isOneShot)
        repository.updateAlarm(saved.copy(title = "Codex"))
        repository.toggleAlarm(id, false)
        repository.toggleAlarm(id, true)
        assertEquals(saved.intervalAnchorMillis, repository.getAlarmById(id)!!.intervalAnchorMillis)
        assertEquals(180, repository.getAlarmById(id)!!.intervalMinutes)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `full day exclusions rejected on save`() = runTest {
        repository.insertAlarm(Alarm(time = LocalTime.NOON, intervalMinutes = 180,
            quietHours = listOf(com.fehmicitiloglu.dailyalarm.domain.model.QuietHours(LocalTime.NOON, LocalTime.NOON))))
    }

}
