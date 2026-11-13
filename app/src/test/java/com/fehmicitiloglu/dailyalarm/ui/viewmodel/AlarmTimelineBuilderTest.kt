package com.fehmicitiloglu.dailyalarm.ui.viewmodel

import com.fehmicitiloglu.dailyalarm.domain.model.Alarm
import com.fehmicitiloglu.dailyalarm.domain.model.AlarmException
import com.fehmicitiloglu.dailyalarm.domain.model.AlarmPause
import com.fehmicitiloglu.dailyalarm.domain.model.AlarmWithDetails
import com.fehmicitiloglu.dailyalarm.domain.model.ExceptionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

class AlarmTimelineBuilderTest {
    private val today = LocalDate.of(2026, 10, 27)
    private val now = today.atTime(8, 0)

    private fun daily(id: Long, hour: Int, enabled: Boolean = true) = AlarmWithDetails(
        Alarm(id = id, time = LocalTime.of(hour, 0), repeatDays = DayOfWeek.entries.toSet(), enabled = enabled)
    )

    @Test
    fun `past alarms are not presented as upcoming and times are sorted`() {
        val groups = AlarmTimelineBuilder.buildTimeline(listOf(daily(1, 15), daily(2, 7), daily(3, 9)), true, now)
        assertEquals(listOf(3L, 1L), groups.first().items.map { it.alarmId })
        assertEquals(listOf(2L, 3L, 1L), groups[1].items.map { it.alarmId })
    }

    @Test
    fun `disabled alarms do not populate the active timeline`() {
        val groups = AlarmTimelineBuilder.buildTimeline(listOf(daily(1, 9, enabled = false)), true, now)
        assertTrue(groups.isEmpty())
    }

    @Test
    fun `future skipped date remains visible with restore status`() {
        val target = today.plusDays(2)
        val details = daily(1, 9).copy(exceptions = listOf(
            AlarmException(alarmId = 1, date = target, type = ExceptionType.SKIPPED)
        ))
        val groups = AlarmTimelineBuilder.buildTimeline(listOf(details), true, now)
        assertEquals(TimelineOccurrenceStatus.NORMAL, groups.first().items.single().status)
        assertEquals(TimelineOccurrenceStatus.SKIPPED, groups.first { it.date == target }.items.single().status)
    }

    @Test
    fun `skipped one shot remains visible on its original date only`() {
        val target = today.plusDays(1)
        val details = AlarmWithDetails(
            alarm = Alarm(id = 1, time = LocalTime.of(9, 0), oneShotDate = target),
            exceptions = listOf(AlarmException(alarmId = 1, date = target, type = ExceptionType.SKIPPED))
        )
        val groups = AlarmTimelineBuilder.buildTimeline(listOf(details), false, now)
        assertEquals(listOf(target), groups.map { it.date })
        assertEquals(TimelineOccurrenceStatus.SKIPPED, groups.single().items.single().status)
        assertFalse(groups.single().items.single().formattedTime.startsWith("09"))
    }

    @Test
    fun `pause includes final date and next day is scheduled`() {
        val details = daily(1, 9).copy(pauses = listOf(
            AlarmPause(alarmId = 1, startDate = today, endDate = today.plusDays(2))
        ))
        val groups = AlarmTimelineBuilder.buildTimeline(listOf(details), true, now)
        assertEquals(TimelineOccurrenceStatus.PAUSED, groups[2].items.single().status)
        assertEquals(TimelineOccurrenceStatus.NORMAL, groups[3].items.single().status)
    }

    @Test
    fun `interval alarm with skipped exception marks occurrences on that date skipped`() {
        val zone = ZoneId.systemDefault()
        val anchor = today.atTime(9, 0).atZone(zone).toInstant().toEpochMilli()
        val details = AlarmWithDetails(
            alarm = Alarm(
                id = 2,
                time = LocalTime.of(9, 0),
                intervalMinutes = 60,
                intervalAnchorMillis = anchor
            ),
            exceptions = listOf(
                AlarmException(alarmId = 2, date = today, type = ExceptionType.SKIPPED)
            )
        )
        val groups = AlarmTimelineBuilder.buildTimeline(listOf(details), true, now)
        val todayGroup = groups.first { it.date == today }
        val tomorrowGroup = groups.first { it.date == today.plusDays(1) }
        assertTrue(todayGroup.items.all { it.status == TimelineOccurrenceStatus.SKIPPED })
        assertTrue(tomorrowGroup.items.all { it.status == TimelineOccurrenceStatus.NORMAL })
    }
}
