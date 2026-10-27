package com.fehmicitiloglu.dailyalarm.data.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.fehmicitiloglu.dailyalarm.data.dao.AlarmDao
import com.fehmicitiloglu.dailyalarm.data.dao.AlarmExceptionDao
import com.fehmicitiloglu.dailyalarm.data.dao.AlarmHistoryDao
import com.fehmicitiloglu.dailyalarm.data.dao.AlarmPauseDao
import com.fehmicitiloglu.dailyalarm.domain.model.Alarm
import com.fehmicitiloglu.dailyalarm.domain.model.AlarmException
import com.fehmicitiloglu.dailyalarm.domain.model.AlarmHistory
import com.fehmicitiloglu.dailyalarm.domain.model.AlarmPause

@Database(
    entities = [
        Alarm::class,
        AlarmException::class,
        AlarmPause::class,
        AlarmHistory::class
    ],
    version = 3,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class AlarmDatabase : RoomDatabase() {
    abstract fun alarmDao(): AlarmDao
    abstract fun alarmExceptionDao(): AlarmExceptionDao
    abstract fun alarmPauseDao(): AlarmPauseDao
    abstract fun alarmHistoryDao(): AlarmHistoryDao

    companion object {
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE alarms ADD COLUMN intervalMinutes INTEGER")
                db.execSQL("ALTER TABLE alarms ADD COLUMN intervalAnchorMillis INTEGER")
                db.execSQL("ALTER TABLE alarms ADD COLUMN quietHours TEXT NOT NULL DEFAULT ''")
            }
        }
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE alarms ADD COLUMN oneShotDate TEXT")
                // Give existing enabled single-use alarms their next due date once.
                db.execSQL("""
                    UPDATE alarms SET oneShotDate = CASE
                        WHEN time > strftime('%H:%M:%S', 'now', 'localtime')
                        THEN date('now', 'localtime')
                        ELSE date('now', 'localtime', '+1 day')
                    END WHERE repeatDays = '' AND enabled = 1
                """.trimIndent())
            }
        }

        @Volatile
        private var INSTANCE: AlarmDatabase? = null

        fun getInstance(context: Context): AlarmDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AlarmDatabase::class.java,
                    "alarm_database"
                )
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
