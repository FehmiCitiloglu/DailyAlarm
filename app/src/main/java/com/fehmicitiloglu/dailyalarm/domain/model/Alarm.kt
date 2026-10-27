package com.fehmicitiloglu.dailyalarm.domain.model

import androidx.room.Entity
import androidx.room.ColumnInfo
import androidx.room.PrimaryKey
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

@Entity(tableName = "alarms")
data class Alarm(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val title: String = "",
    val time: LocalTime,
    val enabled: Boolean = true,
    val repeatDays: Set<DayOfWeek> = emptySet(),
    val soundUri: String? = null,
    val vibrationEnabled: Boolean = true,
    val snoozeDurationMinutes: Int = 5,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    // A single-use alarm keeps its date across restarts instead of moving to tomorrow.
    val oneShotDate: LocalDate? = null,
    val intervalMinutes: Int? = null,
    val intervalAnchorMillis: Long? = null,
    @ColumnInfo(defaultValue = "''") val quietHours: List<QuietHours> = emptyList()
) {
    val name: String get() = title
    val isInterval: Boolean get() = intervalMinutes != null
    val isOneShot: Boolean get() = !isInterval && repeatDays.isEmpty()
}

/** Local daily exclusion, inclusive start and exclusive end; may cross midnight. */
data class QuietHours(val start: LocalTime, val end: LocalTime) {
    fun contains(time: LocalTime): Boolean = when {
        start == end -> true
        start < end -> time >= start && time < end
        else -> time >= start || time < end
    }
}
