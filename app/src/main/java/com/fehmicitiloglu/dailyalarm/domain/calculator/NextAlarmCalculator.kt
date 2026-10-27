package com.fehmicitiloglu.dailyalarm.domain.calculator

import com.fehmicitiloglu.dailyalarm.domain.model.Alarm
import com.fehmicitiloglu.dailyalarm.domain.model.AlarmException
import com.fehmicitiloglu.dailyalarm.domain.model.AlarmPause
import java.time.LocalDate
import java.time.LocalDateTime

object NextAlarmCalculator {

    /** Returns an occurrence strictly after [fromDateTime], respecting single-use dates. */
    fun getNextOccurrence(
        alarm: Alarm,
        fromDateTime: LocalDateTime,
        exceptions: List<AlarmException> = emptyList(),
        pauses: List<AlarmPause> = emptyList(),
    ): LocalDateTime? {
        if (!alarm.enabled) return null
        if (alarm.isInterval) {
            val zone = java.time.ZoneId.systemDefault()
            return IntervalAlarmCalculator.nextInstant(alarm, fromDateTime.atZone(zone).toInstant(), zone, exceptions, pauses)
                ?.atZone(zone)?.toLocalDateTime()
        }

        val skippedDates = exceptions.filter { it.alarmId == alarm.id }.map { it.date }.toSet()
        val validPauses = pauses.filter {
            it.alarmId == alarm.id && !it.endDate.isBefore(it.startDate)
        }
        val fromDate = fromDateTime.toLocalDate()
        val firstDate = if (fromDateTime.toLocalTime().isBefore(alarm.time)) fromDate
            else nextDate(fromDate) ?: return null

        if (alarm.repeatDays.isEmpty()) {
            val date = alarm.oneShotDate ?: firstDate
            val occurrence = date.atTime(alarm.time)
            return occurrence.takeIf {
                it.isAfter(fromDateTime) && date !in skippedDates && validPauses.none { pause ->
                    date in pause.startDate..pause.endDate
                }
            }
        }

        var candidateDate = firstDate
        // Jump over entire pause ranges. A vacation of more than a year must still resume.
        while (true) {
            while (candidateDate.dayOfWeek !in alarm.repeatDays) {
                candidateDate = nextDate(candidateDate) ?: return null
            }
            val pauseEnd = validPauses.filter { candidateDate in it.startDate..it.endDate }
                .maxOfOrNull { it.endDate }
            when {
                pauseEnd != null -> candidateDate = nextDate(pauseEnd) ?: return null
                candidateDate in skippedDates -> candidateDate = nextDate(candidateDate) ?: return null
                else -> return candidateDate.atTime(alarm.time)
            }
        }
    }

    private fun nextDate(date: LocalDate): LocalDate? =
        if (date == LocalDate.MAX) null else date.plusDays(1)
}

fun getNextOccurrence(
    alarm: Alarm,
    fromDateTime: LocalDateTime,
    exceptions: List<AlarmException> = emptyList(),
    pauses: List<AlarmPause> = emptyList(),
): LocalDateTime? = NextAlarmCalculator.getNextOccurrence(alarm, fromDateTime, exceptions, pauses)
