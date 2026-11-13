package com.fehmicitiloglu.dailyalarm.ui.viewmodel

import com.fehmicitiloglu.dailyalarm.R
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalTime
import java.util.Locale

class AlarmFormattingTest {
    @Test
    fun `formatTime formats 24-hour and 12-hour strings using active locale`() {
        val afternoon = LocalTime.of(15, 5)
        assertEquals("15:05", formatTime(afternoon, use24Hour = true, locale = Locale.ENGLISH))
        assertEquals("3:05 PM", formatTime(afternoon, use24Hour = false, locale = Locale.ENGLISH))
        assertEquals("15:05", formatTime(afternoon, use24Hour = true, locale = Locale.forLanguageTag("tr")))
    }

    @Test
    fun `formatIntervalUiText and formatRepeatDaysUiText return expected UiText variants`() {
        assertEquals(UiText.FormattedInterval(180), formatIntervalUiText(180))
        assertEquals("Every 3 h", formatInterval(180))
        assertEquals("Every 45 min", formatInterval(45))
        assertEquals("Every 2 h 15 min", formatInterval(135))

        assertEquals(UiText.Resource(R.string.repeat_once), formatRepeatDaysUiText(emptySet()))
        assertEquals(UiText.Resource(R.string.repeat_every_day_lower), formatRepeatDaysUiText(DayOfWeek.entries.toSet()))
        assertEquals(
            UiText.Resource(R.string.repeat_weekends),
            formatRepeatDaysUiText(setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY))
        )
        val customDays = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY)
        assertEquals(UiText.FormattedDays(customDays), formatRepeatDaysUiText(customDays))
    }
}
