package com.fehmicitiloglu.dailyalarm.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.fehmicitiloglu.dailyalarm.domain.model.AlarmHistory
import kotlinx.coroutines.flow.Flow

@Dao
interface AlarmHistoryDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHistory(history: AlarmHistory): Long

    @Query("SELECT * FROM alarm_history WHERE alarmId = :alarmId ORDER BY timestamp DESC")
    fun getHistoryForAlarm(alarmId: Long): Flow<List<AlarmHistory>>

    @Query("SELECT * FROM alarm_history ORDER BY timestamp DESC LIMIT :limit")
    fun getRecentHistory(limit: Int = 50): Flow<List<AlarmHistory>>
}
