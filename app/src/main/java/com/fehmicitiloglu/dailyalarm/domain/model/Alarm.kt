package com.fehmicitiloglu.dailyalarm.domain.model

import androidx.room.Entity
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
    val oneShotDate: LocalDate? = null
) {
    val name: String get() = title
}
