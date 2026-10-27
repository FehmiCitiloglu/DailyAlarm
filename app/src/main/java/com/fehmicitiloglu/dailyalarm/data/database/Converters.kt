package com.fehmicitiloglu.dailyalarm.data.database

import androidx.room.TypeConverter
import com.fehmicitiloglu.dailyalarm.domain.model.ExceptionType
import com.fehmicitiloglu.dailyalarm.domain.model.HistoryStatus
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

class Converters {

    @TypeConverter
    fun fromLocalTime(value: LocalTime?): String? = value?.toString()

    @TypeConverter
    fun toLocalTime(value: String?): LocalTime? = value?.let { LocalTime.parse(it) }

    @TypeConverter
    fun fromLocalDate(value: LocalDate?): String? = value?.toString()

    @TypeConverter
    fun toLocalDate(value: String?): LocalDate? = value?.let { LocalDate.parse(it) }

    @TypeConverter
    fun fromDayOfWeekSet(value: Set<DayOfWeek>?): String? = value?.joinToString(",") { it.name }

    @TypeConverter
    fun toDayOfWeekSet(value: String?): Set<DayOfWeek>? {
        if (value.isNullOrBlank()) return emptySet()
        return value.split(",")
            .filter { it.isNotBlank() }
            .map { DayOfWeek.valueOf(it) }
            .toSet()
    }

    @TypeConverter
    fun fromExceptionType(value: ExceptionType?): String? = value?.name

    @TypeConverter
    fun toExceptionType(value: String?): ExceptionType? = value?.let { ExceptionType.valueOf(it) }

    @TypeConverter
    fun fromHistoryStatus(value: HistoryStatus?): String? = value?.name

    @TypeConverter
    fun toHistoryStatus(value: String?): HistoryStatus? = value?.let { HistoryStatus.valueOf(it) }
}
