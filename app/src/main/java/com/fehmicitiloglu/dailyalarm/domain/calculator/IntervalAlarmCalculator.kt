package com.fehmicitiloglu.dailyalarm.domain.calculator

import com.fehmicitiloglu.dailyalarm.domain.model.Alarm
import com.fehmicitiloglu.dailyalarm.domain.model.AlarmException
import com.fehmicitiloglu.dailyalarm.domain.model.AlarmPause
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Elapsed-time cadence: exclusions remove ticks, never move the anchor or restart the timer. */
object IntervalAlarmCalculator {
    fun nextInstant(
        alarm: Alarm,
        after: Instant,
        zone: ZoneId = ZoneId.systemDefault(),
        exceptions: List<AlarmException> = emptyList(),
        pauses: List<AlarmPause> = emptyList()
    ): Instant? {
        if (!alarm.enabled) return null
        val minutes = alarm.intervalMinutes?.takeIf { it in 1..10080 } ?: return null
        val anchor = alarm.intervalAnchorMillis ?: return null
        val step = minutes * 60_000L
        val skipped = exceptions.filter { it.alarmId == alarm.id }.map { it.date }.toSet()
        val ownPauses = pauses.filter { it.alarmId == alarm.id && it.endDate >= it.startDate }
        // Overlapping exclusion windows may together cover all 24 hours.
        if (alarm.quietHours.isNotEmpty() && (0 until 1440).all { minute ->
                alarm.quietHours.any { it.contains(java.time.LocalTime.of(minute / 60, minute % 60)) }
            }) return null

        fun tickAtOrAfter(millis: Long): Long {
            val index = maxOf(1L, Math.floorDiv(millis - anchor - 1, step) + 1)
            return Math.addExact(anchor, Math.multiplyExact(index, step))
        }
        var candidate = tickAtOrAfter(after.toEpochMilli() + 1)
        val quietStates = mutableSetOf<String>()
        var transitions = 0
        repeat(4096) {
            val local = Instant.ofEpochMilli(candidate).atZone(zone)
            val date = local.toLocalDate()
            val time = local.toLocalTime()
            val pauseEnd = ownPauses.filter { date in it.startDate..it.endDate }.maxOfOrNull { it.endDate }
            val quiet = alarm.quietHours.filter { it.contains(time) }
            val resumeAt = when {
                pauseEnd != null -> pauseEnd.plusDays(1).atStartOfDay(zone)
                date in skipped -> date.plusDays(1).atStartOfDay(zone)
                quiet.isNotEmpty() -> {
                    val state = "$time/${local.offset}"
                    if (!quietStates.add(state)) {
                        // No phase fits the daily windows at this UTC offset. Try the next DST
                        // regime, if one exists, rather than loop forever for a daily blocked tick.
                        val transition = zone.rules.nextTransition(local.toInstant()) ?: return null
                        if (++transitions > 4) return null
                        quietStates.clear()
                        candidate = tickAtOrAfter(transition.instant.toEpochMilli())
                        return@repeat
                    }
                    quiet.maxOf { window ->
                        val endDate = if (window.start > window.end && time >= window.start) date.plusDays(1) else date
                        endDate.atTime(window.end).atZone(zone)
                    }
                }
                else -> return local.toInstant()
            }
            candidate = tickAtOrAfter(resumeAt.toInstant().toEpochMilli())
        }
        return null
    }
}
