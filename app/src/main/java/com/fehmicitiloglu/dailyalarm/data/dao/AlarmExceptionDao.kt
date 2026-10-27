package com.fehmicitiloglu.dailyalarm.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.fehmicitiloglu.dailyalarm.domain.model.AlarmException
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

@Dao
interface AlarmExceptionDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertException(exception: AlarmException): Long

    @Query("DELETE FROM alarm_exceptions WHERE alarmId = :alarmId AND date = :date")
    suspend fun deleteException(alarmId: Long, date: LocalDate)

    @Query("SELECT * FROM alarm_exceptions WHERE alarmId = :alarmId")
    fun getExceptionsForAlarm(alarmId: Long): Flow<List<AlarmException>>

    @Query("SELECT * FROM alarm_exceptions WHERE alarmId = :alarmId AND date = :date LIMIT 1")
    suspend fun getExceptionForDate(alarmId: Long, date: LocalDate): AlarmException?

    @Query("SELECT * FROM alarm_exceptions WHERE alarmId = :alarmId")
    suspend fun getExceptionsListForAlarm(alarmId: Long): List<AlarmException>
}
