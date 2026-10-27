package com.fehmicitiloglu.dailyalarm.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.fehmicitiloglu.dailyalarm.domain.model.AlarmPause
import kotlinx.coroutines.flow.Flow

@Dao
interface AlarmPauseDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPause(pause: AlarmPause): Long

    @Query("DELETE FROM alarm_pauses WHERE id = :pauseId")
    suspend fun deletePause(pauseId: Long)

    @Query("DELETE FROM alarm_pauses WHERE alarmId = :alarmId")
    suspend fun clearPausesForAlarm(alarmId: Long)

    @Query("SELECT * FROM alarm_pauses WHERE alarmId = :alarmId")
    fun getPausesForAlarm(alarmId: Long): Flow<List<AlarmPause>>

    @Query("SELECT * FROM alarm_pauses WHERE alarmId = :alarmId")
    suspend fun getPausesListForAlarm(alarmId: Long): List<AlarmPause>
}
