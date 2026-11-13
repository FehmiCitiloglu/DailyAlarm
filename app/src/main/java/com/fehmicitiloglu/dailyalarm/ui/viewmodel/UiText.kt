package com.fehmicitiloglu.dailyalarm.ui.viewmodel

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import com.fehmicitiloglu.dailyalarm.R
import com.fehmicitiloglu.dailyalarm.util.AppLocaleHelper
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

sealed interface UiText {
    data class Plain(val value: String) : UiText

    data class Resource(
        @param:StringRes val resId: Int,
        val args: List<Any> = emptyList()
    ) : UiText {
        constructor(@StringRes resId: Int, vararg args: Any) : this(resId, args.toList())
    }

    data class FormattedTime(val time: LocalTime, val use24Hour: Boolean) : UiText

    data class FormattedDate(val date: LocalDate, @param:StringRes val patternResId: Int) : UiText

    data class FormattedDateTime(val dateTime: LocalDateTime, val use24Hour: Boolean) : UiText

    data class FormattedDays(val days: Set<DayOfWeek>) : UiText

    data class FormattedInterval(val minutes: Int) : UiText
}

@Composable
@ReadOnlyComposable
fun currentAppLocale(): Locale {
    val locales = LocalConfiguration.current.locales
    return if (!locales.isEmpty) locales[0] else Locale.ENGLISH
}

@Composable
fun UiText.asString(): String {
    val locale = currentAppLocale()
    return when (this) {
        is UiText.Plain -> value
        is UiText.Resource -> {
            val resolvedArgs = args.map { if (it is UiText) it.asString() else it }.toTypedArray()
            stringResource(resId, *resolvedArgs)
        }
        is UiText.FormattedTime -> formatTime(time, use24Hour, locale)
        is UiText.FormattedDate -> {
            val pattern = stringResource(patternResId)
            date.format(DateTimeFormatter.ofPattern(pattern, locale))
        }
        is UiText.FormattedDateTime -> {
            val today = LocalDate.now()
            val timeStr = formatTime(dateTime.toLocalTime(), use24Hour, locale)
            when (dateTime.toLocalDate()) {
                today -> stringResource(R.string.today_at, timeStr)
                today.plusDays(1) -> stringResource(R.string.tomorrow_at, timeStr)
                else -> {
                    val datePattern = stringResource(R.string.date_pattern_weekday_short)
                    val dateStr = dateTime.format(DateTimeFormatter.ofPattern(datePattern, locale))
                    stringResource(R.string.date_at, dateStr, timeStr)
                }
            }
        }
        is UiText.FormattedDays -> days.sortedBy { it.value }
            .joinToString(" ") { it.getDisplayName(TextStyle.SHORT, locale) }
        is UiText.FormattedInterval -> {
            val hours = minutes / 60
            val remainder = minutes % 60
            when {
                hours > 0 && remainder > 0 -> stringResource(R.string.interval_every_hours_minutes, hours, remainder)
                hours > 0 -> stringResource(R.string.interval_every_hours, hours)
                else -> stringResource(R.string.interval_every_minutes, remainder)
            }
        }
    }
}

fun UiText.asString(context: Context): String {
    val locale = AppLocaleHelper.currentLocale(context)
    return when (this) {
        is UiText.Plain -> value
        is UiText.Resource -> {
            val resolvedArgs = args.map { if (it is UiText) it.asString(context) else it }.toTypedArray()
            context.getString(resId, *resolvedArgs)
        }
        is UiText.FormattedTime -> formatTime(time, use24Hour, locale)
        is UiText.FormattedDate -> {
            val pattern = context.getString(patternResId)
            date.format(DateTimeFormatter.ofPattern(pattern, locale))
        }
        is UiText.FormattedDateTime -> {
            val today = LocalDate.now()
            val timeStr = formatTime(dateTime.toLocalTime(), use24Hour, locale)
            when (dateTime.toLocalDate()) {
                today -> context.getString(R.string.today_at, timeStr)
                today.plusDays(1) -> context.getString(R.string.tomorrow_at, timeStr)
                else -> {
                    val datePattern = context.getString(R.string.date_pattern_weekday_short)
                    val dateStr = dateTime.format(DateTimeFormatter.ofPattern(datePattern, locale))
                    context.getString(R.string.date_at, dateStr, timeStr)
                }
            }
        }
        is UiText.FormattedDays -> days.sortedBy { it.value }
            .joinToString(" ") { it.getDisplayName(TextStyle.SHORT, locale) }
        is UiText.FormattedInterval -> {
            val hours = minutes / 60
            val remainder = minutes % 60
            when {
                hours > 0 && remainder > 0 -> context.getString(R.string.interval_every_hours_minutes, hours, remainder)
                hours > 0 -> context.getString(R.string.interval_every_hours, hours)
                else -> context.getString(R.string.interval_every_minutes, remainder)
            }
        }
    }
}
