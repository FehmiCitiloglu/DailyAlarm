package com.fehmicitiloglu.dailyalarm.ui.viewmodel

import com.fehmicitiloglu.dailyalarm.domain.calculator.NextAlarmCalculator
import com.fehmicitiloglu.dailyalarm.domain.calculator.IntervalAlarmCalculator
import java.time.ZoneId
import com.fehmicitiloglu.dailyalarm.domain.model.AlarmWithDetails
import com.fehmicitiloglu.dailyalarm.domain.model.ExceptionType
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

internal object AlarmTimelineBuilder {
    fun buildTimeline(
        alarmsWithDetails: List<AlarmWithDetails>,
        use24Hour: Boolean,
        now: LocalDateTime
    ): List<DayGroupTimelineUiState> {
        val today = now.toLocalDate()
        val daysToGenerate = 14
        val resultGroups = mutableListOf<DayGroupTimelineUiState>()

        val intervalTicks = alarmsWithDetails.filter { it.alarm.isInterval && it.alarm.enabled }.associate { details ->
            val zone = ZoneId.systemDefault()
            val until = today.plusDays(daysToGenerate.toLong()).atStartOfDay(zone).toInstant()
            details.alarm.id to buildList {
                var after = now.atZone(zone).toInstant()
                repeat(200) {
                    val next = IntervalAlarmCalculator.nextInstant(details.alarm, after, zone) ?: return@buildList
                    if (next >= until) return@buildList
                    add(next.atZone(zone).toLocalDateTime())
                    after = next
                }
            }
        }
        for (i in 0 until daysToGenerate) {
            val date = today.plusDays(i.toLong())
            val itemsForDay = mutableListOf<TimelineItemUiState>()

            for (details in alarmsWithDetails) {
                val alarm = details.alarm
                if (alarm.isInterval) {
                    intervalTicks[alarm.id].orEmpty().filter { it.toLocalDate() == date }.forEach { tick ->
                        val status = when {
                            details.exceptions.any { it.date == date } -> TimelineOccurrenceStatus.SKIPPED
                            details.pauses.any { date in it.startDate..it.endDate } -> TimelineOccurrenceStatus.PAUSED
                            else -> TimelineOccurrenceStatus.NORMAL
                        }
                        itemsForDay.add(TimelineItemUiState(alarm.id, alarm.title.ifBlank { "Interval alarm" },
                            tick.toLocalTime(), date, formatTime(tick.toLocalTime(), use24Hour), status,
                            formatInterval(alarm.intervalMinutes!!)))
                    }
                    continue
                }
                val matchesDate = if (alarm.repeatDays.isEmpty()) {
                    // One-time alarm
                    val next = NextAlarmCalculator.getNextOccurrence(
                        alarm = alarm,
                        fromDateTime = now,
                        exceptions = emptyList(),
                        pauses = emptyList()
                    )
                    (alarm.oneShotDate ?: next?.toLocalDate()) == date
                } else {
                    date.dayOfWeek in alarm.repeatDays
                }

                if (alarm.enabled && matchesDate && date.atTime(alarm.time).isAfter(now)) {
                    val status = when {
                        !alarm.enabled -> TimelineOccurrenceStatus.DISABLED
                        details.exceptions.any { it.date == date && it.type == ExceptionType.SKIPPED } -> TimelineOccurrenceStatus.SKIPPED
                        details.pauses.any { !date.isBefore(it.startDate) && !date.isAfter(it.endDate) } -> TimelineOccurrenceStatus.PAUSED
                        else -> TimelineOccurrenceStatus.NORMAL
                    }

                    itemsForDay.add(
                        TimelineItemUiState(
                            alarmId = alarm.id,
                            alarmTitle = alarm.title.ifBlank { "Alarm" },
                            time = alarm.time,
                            date = date,
                            formattedTime = formatTime(alarm.time, use24Hour),
                            status = status,
                            repeatSummary = formatRepeatDays(alarm.repeatDays)
                        )
                    )
                }
            }

            if (itemsForDay.isNotEmpty()) {
                itemsForDay.sortBy { it.time }
                resultGroups.add(
                    DayGroupTimelineUiState(
                        date = date,
                        formattedDayHeader = formatDayHeader(date, today),
                        items = itemsForDay
                    )
                )
            }
        }

        return resultGroups
    }

    private fun formatDayHeader(date: LocalDate, today: LocalDate): String {
        return when (date) {
            today -> "Today (${date.format(DateTimeFormatter.ofPattern("MMM d"))})"
            today.plusDays(1) -> "Tomorrow (${date.format(DateTimeFormatter.ofPattern("MMM d"))})"
            else -> date.format(DateTimeFormatter.ofPattern("EEEE, MMM d"))
        }
    }

    private fun formatTime(time: LocalTime, use24Hour: Boolean): String {
        val pattern = if (use24Hour) "HH:mm" else "h:mm a"
        return time.format(DateTimeFormatter.ofPattern(pattern))
    }

    private fun formatRepeatDays(repeatDays: Set<DayOfWeek>): String {
        if (repeatDays.isEmpty()) return "Once"
        if (repeatDays.size == 7) return "Every day"
        val weekdays = setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY)
        if (repeatDays == weekdays) return "Weekdays"
        val weekends = setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)
        if (repeatDays == weekends) return "Weekends"

        return repeatDays.sortedBy { it.value }
            .joinToString(" ") { it.getDisplayName(TextStyle.SHORT, Locale.getDefault()) }
    }
}
