package com.fehmicitiloglu.dailyalarm

import android.Manifest
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fehmicitiloglu.dailyalarm.data.database.AlarmDatabase
import com.fehmicitiloglu.dailyalarm.data.repository.AlarmRepositoryImpl
import com.fehmicitiloglu.dailyalarm.domain.model.Alarm
import com.fehmicitiloglu.dailyalarm.domain.model.HistoryStatus
import com.fehmicitiloglu.dailyalarm.receiver.AlarmActionReceiver
import com.fehmicitiloglu.dailyalarm.receiver.AlarmReceiver
import com.fehmicitiloglu.dailyalarm.scheduler.AlarmSchedulerImpl
import com.fehmicitiloglu.dailyalarm.service.AlarmRingtoneService
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDateTime

/** Exercises Android delivery and the real receiver/service/action path, without mocking it. */
@RunWith(AndroidJUnit4::class)
class AlarmDeliveryTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context get() = instrumentation.targetContext

    @Test
    fun simultaneousAlarmsCanBeSnoozedAndDismissedIndependently() = runBlocking {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            instrumentation.uiAutomation.grantRuntimePermission(context.packageName, Manifest.permission.POST_NOTIFICATIONS)
        }
        val manager = context.getSystemService(AlarmManager::class.java)
        assertTrue("The test device must allow exact alarm delivery", Build.VERSION.SDK_INT < 31 || manager.canScheduleExactAlarms())
        val db = AlarmDatabase.getInstance(context)
        val repository = AlarmRepositoryImpl(db.alarmDao(), db.alarmExceptionDao(), db.alarmPauseDao(), db.alarmHistoryDao())
        val scheduler = AlarmSchedulerImpl(context, repository)
        val snoozes = context.getSharedPreferences("pending_snoozes", Context.MODE_PRIVATE)
        val createdIds = mutableListOf<Long>()
        val pendingIntents = mutableListOf<PendingIntent>()
        val scenario = ActivityScenario.launch(MainActivity::class.java)

        try {
            // Both fire at the same wall-clock instant, through AlarmManager and AlarmReceiver.
            val triggerAt = System.currentTimeMillis() + 2_000L
            val time = LocalDateTime.now().plusSeconds(2).withNano(0).toLocalTime()
            repeat(2) { index ->
                val id = repository.insertAlarm(Alarm(
                    title = "Delivery test ${index + 1}",
                    time = time,
                    repeatDays = emptySet(),
                    vibrationEnabled = false,
                    snoozeDurationMinutes = 5
                ))
                createdIds += id
                val broadcast = PendingIntent.getBroadcast(context, 0,
                    Intent(context, AlarmReceiver::class.java).apply {
                        action = AlarmReceiver.ACTION_TRIGGER_ALARM
                        data = Uri.parse("dailyalarm-test://delivery/$id")
                        putExtra(AlarmReceiver.EXTRA_ALARM_ID, id)
                        putExtra(AlarmReceiver.EXTRA_TRIGGER_AT, triggerAt)
                    }, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                pendingIntents += broadcast
                val show = PendingIntent.getActivity(context, 0,
                    Intent(context, MainActivity::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                manager.setAlarmClock(AlarmManager.AlarmClockInfo(triggerAt, show), broadcast)
            }
            val first = createdIds[0]
            val second = createdIds[1]
            awaitCondition("Both exact alarm broadcasts must reach the foreground service", 8_000) {
                AlarmRingtoneService.activeAlarmIds.value.containsAll(createdIds) &&
                    createdIds.all { id -> repository.getHistoryForAlarm(id).first().any { it.status == HistoryStatus.TRIGGERED } }
            }
            createdIds.forEach { id ->
                assertTrue(repository.getHistoryForAlarm(id).first().any { it.status == HistoryStatus.TRIGGERED })
            }

            sendAction(first, AlarmActionReceiver.ACTION_SNOOZE)
            awaitCondition("Snoozing one alarm must preserve the other ringing alarm and persist its snooze", 3_000) {
                first !in AlarmRingtoneService.activeAlarmIds.value &&
                    second in AlarmRingtoneService.activeAlarmIds.value &&
                    snoozes.getLong(first.toString(), 0L) > System.currentTimeMillis()
            }
            assertTrue("Snooze must keep a one-shot alarm enabled", repository.getAlarmById(first)!!.enabled)
            assertTrue(repository.getHistoryForAlarm(first).first().any { it.status == HistoryStatus.SNOOZED })

            // A stale/original dismiss action must also cancel a persisted snooze for this ID.
            sendAction(first, AlarmActionReceiver.ACTION_DISMISS)
            awaitCondition("Dismiss must cancel a snooze and disable only that one-shot alarm", 3_000) {
                !snoozes.contains(first.toString()) && repository.getAlarmById(first)?.enabled == false &&
                    repository.getHistoryForAlarm(first).first().any { it.status == HistoryStatus.DISMISSED }
            }
            assertEquals(setOf(second), AlarmRingtoneService.activeAlarmIds.value.intersect(createdIds.toSet()))
            assertTrue(repository.getAlarmById(second)!!.enabled)

            sendAction(second, AlarmActionReceiver.ACTION_DISMISS)
            awaitCondition("Dismissing the final alarm must stop its service state and disable the one-shot", 3_000) {
                second !in AlarmRingtoneService.activeAlarmIds.value && repository.getAlarmById(second)?.enabled == false
            }
            assertFalse(snoozes.contains(second.toString()))
        } finally {
            pendingIntents.forEach { manager.cancel(it); it.cancel() }
            createdIds.forEach { id ->
                scheduler.cancelAlarm(id)
                repository.deleteAlarm(id)
                context.getSharedPreferences("triggered_occurrences", Context.MODE_PRIVATE)
                    .edit().remove(id.toString()).commit()
            }
            withTimeoutOrNull(2_000) {
                while (AlarmRingtoneService.activeAlarmIds.value.any { it in createdIds }) delay(50)
            }
            scenario.close()
        }
    }

    @Test
    fun intervalRingsReschedulesAndRemainsEnabledAfterDismiss() = runBlocking {
        if (Build.VERSION.SDK_INT >= 33) instrumentation.uiAutomation.grantRuntimePermission(
            context.packageName, Manifest.permission.POST_NOTIFICATIONS)
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        val db = AlarmDatabase.getInstance(context)
        val repository = AlarmRepositoryImpl(db.alarmDao(), db.alarmExceptionDao(), db.alarmPauseDao(), db.alarmHistoryDao())
        val scheduler = AlarmSchedulerImpl(context, repository)
        val anchor = System.currentTimeMillis() - 58_000L
        val id = repository.insertAlarm(Alarm(title = "Interval delivery test", time = java.time.LocalTime.NOON,
            intervalMinutes = 1, intervalAnchorMillis = anchor, vibrationEnabled = false))
        try {
            scheduler.scheduleAlarm(id)
            awaitCondition("Interval must ring through the real scheduler", 8_000) { id in AlarmRingtoneService.activeAlarmIds.value }
            awaitCondition("Next tick must already be scheduled on the original phase", 3_000) {
                context.getSystemService(AlarmManager::class.java).nextAlarmClock?.triggerTime == anchor + 120_000L
            }
            sendAction(id, AlarmActionReceiver.ACTION_DISMISS)
            awaitCondition("Dismiss stops this ring, while interval remains enabled", 3_000) {
                id !in AlarmRingtoneService.activeAlarmIds.value && repository.getHistoryForAlarm(id).first().any {
                    it.status == HistoryStatus.DISMISSED
                }
            }
            assertTrue(repository.getAlarmById(id)!!.enabled)
            assertEquals(anchor, repository.getAlarmById(id)!!.intervalAnchorMillis)
            assertEquals(anchor + 120_000L, context.getSystemService(AlarmManager::class.java).nextAlarmClock!!.triggerTime)
        } finally {
            scheduler.cancelAlarm(id)
            repository.deleteAlarm(id)
            scenario.close()
        }
    }

    private fun sendAction(alarmId: Long, action: String) {
        context.sendBroadcast(Intent(context, AlarmActionReceiver::class.java).apply {
            this.action = action
            putExtra(AlarmActionReceiver.EXTRA_ALARM_ID, alarmId)
        })
    }

    private suspend fun awaitCondition(message: String, timeoutMillis: Long, condition: suspend () -> Boolean) {
        val completed = withTimeoutOrNull(timeoutMillis) {
            while (!condition()) delay(50)
            true
        } ?: false
        assertTrue(message, completed)
    }
}
