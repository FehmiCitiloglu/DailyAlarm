package com.fehmicitiloglu.dailyalarm.ui.viewmodel

import com.fehmicitiloglu.dailyalarm.R
import com.fehmicitiloglu.dailyalarm.domain.calculator.IntervalAlarmCalculator
import com.fehmicitiloglu.dailyalarm.domain.calculator.NextAlarmCalculator
import com.fehmicitiloglu.dailyalarm.domain.model.AlarmWithDetails
import com.fehmicitiloglu.dailyalarm.domain.model.ExceptionType
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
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
                            details.exceptions.any { it.date == date && it.type == ExceptionType.SKIPPED } ->
                                TimelineOccurrenceStatus.SKIPPED
                            details.pauses.any { date in it.startDate..it.endDate } -> TimelineOccurrenceStatus.PAUSED
                            else -> TimelineOccurrenceStatus.NORMAL
                        }
                        val titleText = alarm.title.takeIf { it.isNotBlank() }?.let(UiText::Plain)
                            ?: UiText.Resource(R.string.default_interval_alarm_title)
                        itemsForDay.add(
                            TimelineItemUiState(
                                alarmId = alarm.id,
                                alarmTitle = titleText,
                                time = tick.toLocalTime(),
                                date = date,
                                formattedTime = formatTime(tick.toLocalTime(), use24Hour, Locale.getDefault()),
                                formattedTimeText = UiText.FormattedTime(tick.toLocalTime(), use24Hour),
                                status = status,
                                repeatSummary = formatIntervalUiText(alarm.intervalMinutes!!)
                            )
                        )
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
                        details.exceptions.any { it.date == date && it.type == ExceptionType.SKIPPED } ->
                            TimelineOccurrenceStatus.SKIPPED
                        details.pauses.any { !date.isBefore(it.startDate) && !date.isAfter(it.endDate) } ->
                            TimelineOccurrenceStatus.PAUSED
                        else -> TimelineOccurrenceStatus.NORMAL
                    }

                    val titleText = alarm.title.takeIf { it.isNotBlank() }?.let(UiText::Plain)
                        ?: UiText.Resource(R.string.default_alarm_title)
                    itemsForDay.add(
                        TimelineItemUiState(
                            alarmId = alarm.id,
                            alarmTitle = titleText,
                            time = alarm.time,
                            date = date,
                            formattedTime = formatTime(alarm.time, use24Hour, Locale.getDefault()),
                            formattedTimeText = UiText.FormattedTime(alarm.time, use24Hour),
                            status = status,
                            repeatSummary = formatRepeatDaysUiText(alarm.repeatDays)
                        )
                    )
                }
            }

            if (itemsForDay.isNotEmpty()) {
                itemsForDay.sortBy { it.time }
                resultGroups.add(
                    DayGroupTimelineUiState(
                        date = date,
                        formattedDayHeader = formatDayHeaderUiText(date, today),
                        items = itemsForDay
                    )
                )
            }
        }

        return resultGroups
    }

    private fun formatDayHeaderUiText(date: LocalDate, today: LocalDate): UiText {
        return when (date) {
            today -> UiText.Resource(
                R.string.timeline_today_header,
                UiText.FormattedDate(date, R.string.date_pattern_short)
            )
            today.plusDays(1) -> UiText.Resource(
                R.string.timeline_tomorrow_header,
                UiText.FormattedDate(date, R.string.date_pattern_short)
            )
            else -> UiText.FormattedDate(date, R.string.date_pattern_weekday_full)
        }
    }
}
