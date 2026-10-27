package com.fehmicitiloglu.dailyalarm.domain.calculator

import com.fehmicitiloglu.dailyalarm.domain.model.*
import org.junit.Assert.*
import org.junit.Test
import java.time.*

class IntervalAlarmCalculatorTest {
    private val zone = ZoneId.of("Europe/Istanbul")
    private val start = LocalDateTime.of(2026, 10, 27, 10, 0).atZone(zone).toInstant()
    private val quiet = QuietHours(LocalTime.of(23, 0), LocalTime.of(8, 0))
    private fun alarm(minutes: Int = 300, windows: List<QuietHours> = listOf(quiet)) = Alarm(
        id = 1, time = LocalTime.of(10, 0), intervalMinutes = minutes,
        intervalAnchorMillis = start.toEpochMilli(), quietHours = windows)
    private fun rings(alarm: Alarm, count: Int): List<LocalDateTime> = buildList {
        var after = start
        repeat(count) {
            val next = IntervalAlarmCalculator.nextInstant(alarm, after, zone)!!
            add(next.atZone(zone).toLocalDateTime()); after = next
        }
    }

    @Test fun `user five hour example keeps phase across excluded night`() {
        assertEquals(listOf("2026-10-27T15:00", "2026-10-27T20:00", "2026-10-28T11:00", "2026-10-28T16:00"),
            rings(alarm(), 4).map { it.toString() })
    }
    @Test fun `user can choose three hours instead of five`() {
        assertEquals(listOf(13, 16, 19, 22, 10), rings(alarm(180), 5).map { it.hour })
        assertEquals(LocalDate.of(2026, 10, 28), rings(alarm(180), 5).last().toLocalDate())
    }
    @Test fun `custom minutes and quiet hours switched off`() {
        assertEquals(start.plusSeconds(90 * 60), IntervalAlarmCalculator.nextInstant(alarm(90, emptyList()), start, zone))
    }
    @Test fun `quiet start excludes and end permits exact boundary`() {
        val a = alarm(60)
        val beforeNight = LocalDateTime.of(2026, 10, 27, 22, 0).atZone(zone).toInstant()
        assertEquals(LocalDateTime.of(2026, 10, 28, 8, 0),
            IntervalAlarmCalculator.nextInstant(a, beforeNight, zone)!!.atZone(zone).toLocalDateTime())
    }
    @Test fun `multiple exclusions and daytime window preserve cadence`() {
        val a = alarm(180, listOf(quiet, QuietHours(LocalTime.NOON, LocalTime.of(17, 0))))
        assertEquals(19, rings(a, 1).single().hour)
    }
    @Test fun `skip today drops every today tick without resetting tomorrow`() {
        val skip = AlarmException(alarmId = 1, date = start.atZone(zone).toLocalDate(), type = ExceptionType.SKIPPED)
        val next = IntervalAlarmCalculator.nextInstant(alarm(), start, zone, listOf(skip))!!
        assertEquals(LocalDateTime.of(2026, 10, 28, 11, 0), next.atZone(zone).toLocalDateTime())
    }
    @Test fun `long pause jumps ahead and retains original phase`() {
        val pause = AlarmPause(alarmId = 1, startDate = LocalDate.of(2026, 10, 27), endDate = LocalDate.of(2030, 10, 27))
        val next = IntervalAlarmCalculator.nextInstant(alarm(), start, zone, pauses = listOf(pause))!!
        assertTrue(next.atZone(zone).toLocalDate() > pause.endDate)
        assertEquals(0L, (next.toEpochMilli() - start.toEpochMilli()) % (300 * 60_000L))
    }
    @Test fun `app reopening and reboot do not restart interval`() {
        val a = alarm(300, emptyList())
        assertEquals(start.plusSeconds(600 * 60), IntervalAlarmCalculator.nextInstant(a, start.plusSeconds(420 * 60), zone))
        assertEquals(start.plusSeconds(600 * 60), IntervalAlarmCalculator.nextInstant(a.copy(), start.plusSeconds(450 * 60), zone))
    }
    @Test fun `duration stays exact through spring daylight saving`() {
        val berlin = ZoneId.of("Europe/Berlin")
        val anchor = ZonedDateTime.of(2026, 3, 29, 0, 0, 0, 0, berlin).toInstant()
        val a = alarm(180, emptyList()).copy(intervalAnchorMillis = anchor.toEpochMilli())
        val next = IntervalAlarmCalculator.nextInstant(a, anchor, berlin)!!
        assertEquals(Duration.ofHours(3), Duration.between(anchor, next))
        assertEquals(4, next.atZone(berlin).hour)
    }
    @Test fun `interval never fitting outside quiet hours returns null`() {
        assertNull(IntervalAlarmCalculator.nextInstant(alarm(1440, listOf(QuietHours(LocalTime.of(9, 0), LocalTime.of(11, 0)))), start, zone))
    }
    @Test fun `combined windows covering entire day do not loop`() {
        assertNull(IntervalAlarmCalculator.nextInstant(alarm(60, listOf(
            QuietHours(LocalTime.MIDNIGHT, LocalTime.NOON), QuietHours(LocalTime.NOON, LocalTime.MIDNIGHT))), start, zone))
    }
    @Test fun `disabled or invalid intervals have no occurrence`() {
        assertNull(IntervalAlarmCalculator.nextInstant(alarm().copy(enabled = false), start, zone))
        assertNull(IntervalAlarmCalculator.nextInstant(alarm(0), start, zone))
    }
}
