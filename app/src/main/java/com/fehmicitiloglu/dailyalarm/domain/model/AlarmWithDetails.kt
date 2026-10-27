package com.fehmicitiloglu.dailyalarm.domain.model

import androidx.room.Embedded
import androidx.room.Relation

data class AlarmWithDetails(
    @Embedded
    val alarm: Alarm,

    @Relation(
        parentColumn = "id",
        entityColumn = "alarmId"
    )
    val exceptions: List<AlarmException> = emptyList(),

    @Relation(
        parentColumn = "id",
        entityColumn = "alarmId"
    )
    val pauses: List<AlarmPause> = emptyList(),

    @Relation(
        parentColumn = "id",
        entityColumn = "alarmId"
    )
    val history: List<AlarmHistory> = emptyList()
)
