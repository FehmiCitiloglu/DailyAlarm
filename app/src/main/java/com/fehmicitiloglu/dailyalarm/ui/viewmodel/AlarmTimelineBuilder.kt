package com.fehmicitiloglu.dailyalarm.ui.viewmodel

import com.fehmicitiloglu.dailyalarm.domain.calculator.NextAlarmCalculator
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

        for (i in 0 until daysToGenerate) {
            val date = today.plusDays(i.toLong())
            val itemsForDay = mutableListOf<TimelineItemUiState>()

            for (details in alarmsWithDetails) {
                val alarm = details.alarm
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
