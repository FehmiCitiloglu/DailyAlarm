package com.fehmicitiloglu.dailyalarm.scheduler

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

class AlarmTimeResolverTest {
    private val berlin = ZoneId.of("Europe/Berlin")

    @Test fun `fall overlap chooses second occurrence when first is in past`() {
        val trigger = AlarmTimeResolver.nextTriggerMillis(
            listOf(LocalDateTime.parse("2026-10-25T02:30")), berlin, Instant.parse("2026-10-25T00:45:00Z")
        )
        assertEquals(Instant.parse("2026-10-25T01:30:00Z").toEpochMilli(), trigger)
    }

    @Test fun `consumed alarm does not fire twice in fall overlap after reschedule`() {
        val consumed = LocalDateTime.parse("2026-10-25T02:30")
        val trigger = AlarmTimeResolver.nextTriggerMillis(
            listOf(consumed, LocalDateTime.parse("2026-10-26T02:30")), berlin,
            Instant.parse("2026-10-25T00:31:00Z"), consumed
        )
        assertEquals(Instant.parse("2026-10-26T01:30:00Z").toEpochMilli(), trigger)
    }

    @Test fun `fall overlap chooses first future occurrence`() {
        val trigger = AlarmTimeResolver.nextTriggerMillis(
            listOf(LocalDateTime.parse("2026-10-25T02:30")), berlin, Instant.parse("2026-10-25T00:00:00Z")
        )
        assertEquals(Instant.parse("2026-10-25T00:30:00Z").toEpochMilli(), trigger)
    }

    @Test fun `spring gap shifts nonexistent time forward`() {
        val trigger = AlarmTimeResolver.nextTriggerMillis(
            listOf(LocalDateTime.parse("2026-03-29T02:30")), berlin, Instant.parse("2026-03-29T01:00:00Z")
        )
        assertEquals(Instant.parse("2026-03-29T01:30:00Z").toEpochMilli(), trigger)
    }

    @Test fun `never schedules past or equal instants`() {
        assertNull(AlarmTimeResolver.nextTriggerMillis(
            listOf(LocalDateTime.parse("2026-10-27T07:00")), ZoneId.of("Europe/Istanbul"), Instant.parse("2026-10-27T04:00:00Z")
        ))
    }

    @Test fun `selects earliest future candidate regardless of candidate order`() {
        val trigger = AlarmTimeResolver.nextTriggerMillis(
            listOf(LocalDateTime.parse("2026-10-28T07:00"), LocalDateTime.parse("2026-10-27T07:00")),
            ZoneId.of("Europe/Istanbul"), Instant.parse("2026-10-27T03:59:00Z")
        )
        assertEquals(Instant.parse("2026-10-27T04:00:00Z").toEpochMilli(), trigger)
    }
}
