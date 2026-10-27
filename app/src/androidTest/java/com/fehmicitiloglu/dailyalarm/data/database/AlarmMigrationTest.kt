package com.fehmicitiloglu.dailyalarm.data.database

import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class AlarmMigrationTest {
    @Test
    fun versionOneMigratesWithoutLosingAlarmsOrOverrides() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val databaseName = "alarm-migration-test"
        context.deleteDatabase(databaseName)
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(databaseName)
                .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("""CREATE TABLE alarms (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            title TEXT NOT NULL, time TEXT NOT NULL, enabled INTEGER NOT NULL,
                            repeatDays TEXT NOT NULL, soundUri TEXT, vibrationEnabled INTEGER NOT NULL,
                            snoozeDurationMinutes INTEGER NOT NULL, createdAt INTEGER NOT NULL,
                            updatedAt INTEGER NOT NULL)""")
                        db.execSQL("""CREATE TABLE alarm_exceptions (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            alarmId INTEGER NOT NULL, date TEXT NOT NULL, type TEXT NOT NULL,
                            FOREIGN KEY(alarmId) REFERENCES alarms(id) ON UPDATE NO ACTION ON DELETE CASCADE)""")
                        db.execSQL("CREATE UNIQUE INDEX index_alarm_exceptions_alarmId_date ON alarm_exceptions (alarmId, date)")
                        db.execSQL("""CREATE TABLE alarm_pauses (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            alarmId INTEGER NOT NULL, startDate TEXT NOT NULL, endDate TEXT NOT NULL, reason TEXT,
                            FOREIGN KEY(alarmId) REFERENCES alarms(id) ON UPDATE NO ACTION ON DELETE CASCADE)""")
                        db.execSQL("CREATE INDEX index_alarm_pauses_alarmId ON alarm_pauses (alarmId)")
                        db.execSQL("""CREATE TABLE alarm_history (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            alarmId INTEGER NOT NULL, timestamp INTEGER NOT NULL, status TEXT NOT NULL,
                            FOREIGN KEY(alarmId) REFERENCES alarms(id) ON UPDATE NO ACTION ON DELETE CASCADE)""")
                        db.execSQL("CREATE INDEX index_alarm_history_alarmId ON alarm_history (alarmId)")
                    }
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                }).build()
        )
        helper.writableDatabase.apply {
            execSQL("INSERT INTO alarms VALUES (1, 'Once', '23:59', 1, '', NULL, 1, 5, 100, 200)")
            execSQL("INSERT INTO alarms VALUES (2, 'Weekday', '07:30', 1, 'MONDAY', NULL, 1, 5, 100, 200)")
            execSQL("INSERT INTO alarm_exceptions VALUES (1, 2, '2026-10-28', 'SKIPPED')")
            execSQL("INSERT INTO alarm_pauses VALUES (1, 2, '2026-11-01', '2026-11-05', 'Vacation')")
            execSQL("INSERT INTO alarm_history VALUES (1, 2, 300, 'DISMISSED')")
        }
        helper.close()

        val database = Room.databaseBuilder(context, AlarmDatabase::class.java, databaseName)
            .addMigrations(AlarmDatabase.MIGRATION_1_2, AlarmDatabase.MIGRATION_2_3).build()
        try {
            // Opening via the DAO makes Room validate the migrated schema as well.
            val once = database.alarmDao().getAlarmById(1)!!
            assertEquals("Once", once.title)
            assertEquals(100L, once.createdAt)
            assertNotNull(once.oneShotDate)
            assertNull(once.intervalMinutes)
            assertEquals(emptyList<com.fehmicitiloglu.dailyalarm.domain.model.QuietHours>(), once.quietHours)
            val today = LocalDate.now()
            check(once.oneShotDate == today || once.oneShotDate == today.plusDays(1))
            val recurring = database.alarmDao().getAlarmWithDetailsById(2).first()!!
            assertNull(recurring.alarm.oneShotDate)
            assertEquals(1, recurring.exceptions.size)
            assertEquals(1, recurring.pauses.size)
            assertEquals(1, recurring.history.size)
        } finally {
            database.close()
            context.deleteDatabase(databaseName)
        }
    }
}
