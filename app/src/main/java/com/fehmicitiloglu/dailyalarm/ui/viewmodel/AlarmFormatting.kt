package com.fehmicitiloglu.dailyalarm.ui.viewmodel

import com.fehmicitiloglu.dailyalarm.R
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

fun formatInterval(minutes: Int): String {
    val hours = minutes / 60
    val remainder = minutes % 60
    val duration = listOfNotNull(
        hours.takeIf { it > 0 }?.let { "$it h" },
        remainder.takeIf { it > 0 }?.let { "$it min" }
    ).joinToString(" ")
    return "Every $duration"
}

fun formatIntervalUiText(minutes: Int): UiText = UiText.FormattedInterval(minutes)

fun formatTime(time: LocalTime, use24Hour: Boolean, locale: Locale = Locale.getDefault()): String {
    val pattern = if (use24Hour) "HH:mm" else "h:mm a"
    return time.format(DateTimeFormatter.ofPattern(pattern, locale))
}

fun formatRepeatDaysUiText(repeatDays: Set<java.time.DayOfWeek>): UiText {
    if (repeatDays.isEmpty()) return UiText.Resource(R.string.repeat_once)
    if (repeatDays.size == 7) return UiText.Resource(R.string.repeat_every_day_lower)
    val weekdays = setOf(
        java.time.DayOfWeek.MONDAY,
        java.time.DayOfWeek.TUESDAY,
        java.time.DayOfWeek.WEDNESDAY,
        java.time.DayOfWeek.THURSDAY,
        java.time.DayOfWeek.FRIDAY
    )
    if (repeatDays == weekdays) return UiText.Resource(R.string.repeat_weekdays)
    val weekends = setOf(java.time.DayOfWeek.SATURDAY, java.time.DayOfWeek.SUNDAY)
    if (repeatDays == weekends) return UiText.Resource(R.string.repeat_weekends)
    return UiText.FormattedDays(repeatDays)
}
