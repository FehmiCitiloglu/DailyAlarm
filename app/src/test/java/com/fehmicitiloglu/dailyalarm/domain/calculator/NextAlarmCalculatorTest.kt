package com.fehmicitiloglu.dailyalarm.domain.calculator

import com.fehmicitiloglu.dailyalarm.domain.model.Alarm
import com.fehmicitiloglu.dailyalarm.domain.model.AlarmException
import com.fehmicitiloglu.dailyalarm.domain.model.AlarmPause
import com.fehmicitiloglu.dailyalarm.domain.model.ExceptionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class NextAlarmCalculatorTest {

    @Test
    fun `test disabled alarm returns null`() {
        val alarm = Alarm(
            id = 1,
            title = "Test",
            time = LocalTime.of(8, 0),
            enabled = false
        )
        val fromDateTime = LocalDateTime.of(2026, 3, 30, 7, 0)
        val next = getNextOccurrence(alarm, fromDateTime)
        assertNull(next)
    }

    @Test
    fun `test daily alarm before alarm time returns today`() {
        val alarm = Alarm(
            id = 1,
            title = "Morning Alarm",
            time = LocalTime.of(8, 0),
            enabled = true,
            repeatDays = setOf(
                DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
                DayOfWeek.THURSDAY, DayOfWeek.FRIDAY, DayOfWeek.SATURDAY, DayOfWeek.SUNDAY
            )
        )
        val fromDateTime = LocalDateTime.of(2026, 3, 30, 7, 0) // Monday 7:00 AM
        val next = getNextOccurrence(alarm, fromDateTime)

        assertEquals(LocalDateTime.of(2026, 3, 30, 8, 0), next)
    }

    @Test
    fun `test daily alarm after alarm time returns tomorrow`() {
        val alarm = Alarm(
            id = 1,
            title = "Morning Alarm",
            time = LocalTime.of(8, 0),
            enabled = true,
            repeatDays = DayOfWeek.entries.toSet()
        )
        val fromDateTime = LocalDateTime.of(2026, 3, 30, 9, 0) // Monday 9:00 AM
        val next = getNextOccurrence(alarm, fromDateTime)

        assertEquals(LocalDateTime.of(2026, 3, 31, 8, 0), next)
    }

    @Test
    fun `test weekday alarm skips weekend`() {
        val alarm = Alarm(
            id = 1,
            title = "Work Alarm",
            time = LocalTime.of(7, 30),
            enabled = true,
            repeatDays = setOf(
                DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
                DayOfWeek.THURSDAY, DayOfWeek.FRIDAY
            )
        )
        // Friday 8:00 AM (after 7:30)
        val fromDateTime = LocalDateTime.of(2026, 4, 3, 8, 0)
        val next = getNextOccurrence(alarm, fromDateTime)

        // Should return next Monday 7:30 AM
        assertEquals(LocalDateTime.of(2026, 4, 6, 7, 30), next)
    }

    @Test
    fun `test skipped date moves next occurrence to following day without disabling alarm`() {
        val alarm = Alarm(
            id = 1,
            title = "Daily Alarm",
            time = LocalTime.of(8, 0),
            enabled = true,
            repeatDays = DayOfWeek.entries.toSet()
        )
        val fromDateTime = LocalDateTime.of(2026, 3, 30, 7, 0) // Monday 7:00 AM
        val exceptions = listOf(
            AlarmException(
                id = 1,
                alarmId = 1,
                date = LocalDate.of(2026, 3, 30),
                type = ExceptionType.SKIPPED
            )
        )

        val next = getNextOccurrence(alarm, fromDateTime, exceptions = exceptions)

        // Core rule: skipping moves to next occurrence, alarm remains enabled
        assertTrue(alarm.enabled)
        assertEquals(LocalDateTime.of(2026, 3, 31, 8, 0), next)
    }

    @Test
    fun `test pause range skips all dates within range`() {
        val alarm = Alarm(
            id = 1,
            title = "Daily Alarm",
            time = LocalTime.of(8, 0),
            enabled = true,
            repeatDays = DayOfWeek.entries.toSet()
        )
        val fromDateTime = LocalDateTime.of(2026, 3, 30, 7, 0) // Monday 7:00 AM
        val pauses = listOf(
            AlarmPause(
                id = 1,
                alarmId = 1,
                startDate = LocalDate.of(2026, 3, 30),
                endDate = LocalDate.of(2026, 4, 1),
                reason = "Vacation"
            )
        )

        val next = getNextOccurrence(alarm, fromDateTime, pauses = pauses)

        // Should skip 30th, 31st, 1st and return 2nd
        assertEquals(LocalDateTime.of(2026, 4, 2, 8, 0), next)
    }

    @Test
    fun `test combined exceptions and pauses with custom recurrence`() {
        val alarm = Alarm(
            id = 1,
            title = "MWF Alarm",
            time = LocalTime.of(8, 0),
            enabled = true,
            repeatDays = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY)
        )
        val fromDateTime = LocalDateTime.of(2026, 3, 30, 7, 0) // Monday

        // Exception on Monday March 30
        val exceptions = listOf(
            AlarmException(1, 1, LocalDate.of(2026, 3, 30), ExceptionType.SKIPPED)
        )
        // Pause covering Wednesday April 1
        val pauses = listOf(
            AlarmPause(1, 1, LocalDate.of(2026, 4, 1), LocalDate.of(2026, 4, 2), "Rest")
        )

        val next = getNextOccurrence(alarm, fromDateTime, exceptions, pauses)

        // Monday 30th skipped -> Next candidate Wed April 1 -> Paused -> Next candidate Fri April 3
        assertEquals(LocalDateTime.of(2026, 4, 3, 8, 0), next)
    }

    @Test
    fun `single use alarm expires instead of moving to tomorrow`() {
        val alarm = Alarm(id = 1, time = LocalTime.of(8, 0), oneShotDate = LocalDate.of(2026, 3, 30))
        assertEquals(LocalDateTime.of(2026, 3, 30, 8, 0),
            getNextOccurrence(alarm, LocalDateTime.of(2026, 3, 30, 7, 0)))
        assertNull(getNextOccurrence(alarm, LocalDateTime.of(2026, 3, 30, 8, 0)))
        assertNull(getNextOccurrence(alarm, LocalDateTime.of(2026, 3, 31, 7, 0)))
    }

    @Test
    fun `skipping a single use date does not create another occurrence`() {
        val date = LocalDate.of(2026, 3, 30)
        val alarm = Alarm(id = 1, time = LocalTime.of(8, 0), oneShotDate = date)
        assertNull(getNextOccurrence(alarm, date.atTime(7, 0),
            exceptions = listOf(AlarmException(alarmId = 1, date = date, type = ExceptionType.SKIPPED))))
        assertNull(getNextOccurrence(alarm, date.atTime(7, 0),
            pauses = listOf(AlarmPause(alarmId = 1, startDate = date, endDate = date.plusDays(1)))))
    }

    @Test
    fun `unpersisted single use alarm chooses only its next time`() {
        val alarm = Alarm(id = 1, time = LocalTime.of(8, 0))
        assertEquals(LocalDateTime.of(2026, 3, 31, 8, 0),
            getNextOccurrence(alarm, LocalDateTime.of(2026, 3, 30, 9, 0)))
    }

    @Test
    fun `long overlapping pauses resume after the complete range`() {
        val alarm = Alarm(id = 1, time = LocalTime.of(8, 0), repeatDays = DayOfWeek.entries.toSet())
        val start = LocalDate.of(2026, 3, 30)
        val pauses = listOf(
            AlarmPause(alarmId = 1, startDate = start, endDate = start.plusYears(2)),
            AlarmPause(alarmId = 1, startDate = start.plusYears(1), endDate = start.plusYears(3))
        )
        assertEquals(start.plusYears(3).plusDays(1).atTime(8, 0),
            getNextOccurrence(alarm, start.atTime(7, 0), pauses = pauses))
    }

    @Test
    fun `exceptions and pauses for another alarm do not suppress this alarm`() {
        val date = LocalDate.of(2026, 3, 30)
        val alarm = Alarm(id = 1, time = LocalTime.of(8, 0), repeatDays = DayOfWeek.entries.toSet())
        assertEquals(date.atTime(8, 0), getNextOccurrence(alarm, date.atTime(7, 0),
            listOf(AlarmException(alarmId = 2, date = date, type = ExceptionType.SKIPPED)),
            listOf(AlarmPause(alarmId = 2, startDate = date, endDate = date.plusYears(1)))))
    }

    @Test
    fun `recurrence at the exact baseline advances to next matching day`() {
        val date = LocalDate.of(2026, 3, 30)
        val alarm = Alarm(id = 1, time = LocalTime.of(8, 0), repeatDays = setOf(DayOfWeek.MONDAY))
        assertEquals(date.plusWeeks(1).atTime(8, 0), getNextOccurrence(alarm, date.atTime(8, 0)))
    }

    @Test
    fun `pause extending to maximum date has no future occurrence`() {
        val date = LocalDate.of(2026, 3, 30)
        val alarm = Alarm(id = 1, time = LocalTime.of(8, 0), repeatDays = DayOfWeek.entries.toSet())
        assertNull(getNextOccurrence(alarm, date.atTime(7, 0), pauses = listOf(
            AlarmPause(alarmId = 1, startDate = date, endDate = LocalDate.MAX)
        )))
    }

}
