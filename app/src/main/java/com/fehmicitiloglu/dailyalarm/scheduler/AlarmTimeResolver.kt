package com.fehmicitiloglu.dailyalarm.scheduler

import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/** Resolve wall-clock times without accidentally scheduling an instant in the past at DST. */
internal object AlarmTimeResolver {
    fun nextTriggerMillis(
        candidates: List<LocalDateTime>,
        zone: ZoneId,
        now: Instant,
        consumedOccurrence: LocalDateTime? = null
    ): Long? =
        candidates.filterNot { it == consumedOccurrence }.flatMap { candidate ->
            val offsets = zone.rules.getValidOffsets(candidate)
            // In a spring gap, move forward by the gap, matching ZonedDateTime's documented policy.
            if (offsets.isEmpty()) listOf(candidate.atZone(zone).toInstant())
            else offsets.map(candidate::toInstant)
        }.filter { it.isAfter(now) }.minOrNull()?.toEpochMilli()
}
