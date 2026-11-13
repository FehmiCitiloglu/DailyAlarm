package com.fehmicitiloglu.dailyalarm

import android.content.Context
import android.os.ParcelFileDescriptor
import android.provider.Settings
import android.text.format.DateFormat
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fehmicitiloglu.dailyalarm.data.database.AlarmDatabase
import com.fehmicitiloglu.dailyalarm.data.repository.AlarmRepositoryImpl
import com.fehmicitiloglu.dailyalarm.data.repository.SettingsRepository
import com.fehmicitiloglu.dailyalarm.domain.model.Alarm
import com.fehmicitiloglu.dailyalarm.domain.model.QuietHours
import com.fehmicitiloglu.dailyalarm.scheduler.AlarmSchedulerImpl
import com.fehmicitiloglu.dailyalarm.ui.viewmodel.AddEditAlarmViewModel
import com.fehmicitiloglu.dailyalarm.ui.viewmodel.UiText
import com.fehmicitiloglu.dailyalarm.util.AppLocaleHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.BufferedReader
import java.io.InputStreamReader
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

@RunWith(AndroidJUnit4::class)
class LocalizationAndDeviceFormatTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context get() = instrumentation.targetContext

    @Before
    fun resetState() = runBlocking {
        AppLocaleHelper.setSelectedLanguage(context, AppLocaleHelper.LANGUAGE_SYSTEM)
        val db = AlarmDatabase.getInstance(context)
        db.alarmDao().getAllAlarms().first().forEach { AlarmSchedulerImpl(context).cancelAlarm(it.id) }
        db.clearAllTables()
        SettingsRepository(context).clearUse24HourFormatOverride()
    }

    @After
    fun tearDown() = resetState()

    @Test
    fun deviceTimeFormatIsFollowedByDefaultAndExplicitOverrideWins() = runBlocking {
        val original = Settings.System.getString(context.contentResolver, Settings.System.TIME_12_24)
        val repo = SettingsRepository(context)
        try {
            repo.clearUse24HourFormatOverride()

            runShell("settings put system time_12_24 12")
            repo.refreshDeviceTimeFormat()
            assertFalse("Device 12h setting should be reflected", DateFormat.is24HourFormat(context))
            assertFalse("Default app setting should read device 12h", repo.use24HourFormat.first())

            runShell("settings put system time_12_24 24")
            repo.refreshDeviceTimeFormat()
            assertTrue("Device 24h setting should be reflected", DateFormat.is24HourFormat(context))
            assertTrue("Default app setting should read device 24h", repo.use24HourFormat.first())

            repo.setUse24HourFormat(false)
            repo.refreshDeviceTimeFormat()
            assertFalse("Explicit user preference must override device 24h", repo.use24HourFormat.first())
        } finally {
            if (original == null) {
                runShell("settings delete system time_12_24")
            } else {
                runShell("settings put system time_12_24 $original")
            }
            repo.clearUse24HourFormatOverride()
            repo.refreshDeviceTimeFormat()
        }
    }

    @Test
    fun turkishLocaleDisplaysDistinctDayChipsAndTranslatedSettings() {
        AppLocaleHelper.setSelectedLanguage(context, AppLocaleHelper.LANGUAGE_TR)
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        try {
            compose.onAllNodesWithText("Alarmlar", useUnmergedTree = true).assertCountEquals(2)
            compose.onAllNodesWithText("Alarmlar", useUnmergedTree = true).onFirst().assertIsDisplayed()
            compose.onNodeWithText("Yaklaşan", useUnmergedTree = true).assertIsDisplayed()
            compose.onNodeWithText("Ayarlar", useUnmergedTree = true).performClick()

            compose.onNodeWithText("Görünüm").assertIsDisplayed()
            compose.onNodeWithText("Dil").assertIsDisplayed()
            compose.onNodeWithText("24 saatlik biçim").assertIsDisplayed()

            compose.onAllNodesWithText("Alarmlar", useUnmergedTree = true).onFirst().performClick()
            compose.onNodeWithText("Alarm ekle", useUnmergedTree = true).performClick()

            // Verify Turkish day chips remain distinct (Monday "Pzt" and Sunday "Paz" do not collide as "Pz").
            compose.onNodeWithText("Pzt").performScrollTo().assertIsDisplayed()
            compose.onNodeWithText("Paz").performScrollTo().assertIsDisplayed()
            compose.onNodeWithContentDescription("Pazartesi").assertIsDisplayed()
            compose.onNodeWithContentDescription("Pazar").assertIsDisplayed()
        } finally {
            scenario.close()
        }
    }

    @Test
    fun claimOccurrenceIsScopedByLocalDateAndRescheduleDisablesExpiredOneShot() = runBlocking {
        val db = AlarmDatabase.getInstance(context)
        val repository = AlarmRepositoryImpl(db.alarmDao(), db.alarmExceptionDao(), db.alarmPauseDao(), db.alarmHistoryDao())
        val scheduler = AlarmSchedulerImpl(context, repository)

        val day1 = LocalDate.of(2026, 11, 13)
        val day2 = LocalDate.of(2026, 11, 14)
        val alarmTime = LocalTime.of(23, 59)

        assertTrue(scheduler.claimOccurrence(42L, alarmTime, day1))
        assertFalse("Duplicate claim on same date/time must be blocked", scheduler.claimOccurrence(42L, alarmTime, day1))
        assertTrue("Claim on next date must succeed after midnight", scheduler.claimOccurrence(42L, alarmTime, day2))

        val expiredOneShotId = db.alarmDao().insertAlarm(
            Alarm(
                title = "Expired one-shot",
                time = LocalTime.now().minusMinutes(5).withSecond(0).withNano(0),
                oneShotDate = LocalDate.now().minusDays(1),
                enabled = true
            )
        )
        val snoozedOneShotId = db.alarmDao().insertAlarm(
            Alarm(
                title = "Snoozed one-shot",
                time = LocalTime.now().minusMinutes(5).withSecond(0).withNano(0),
                oneShotDate = LocalDate.now().minusDays(1),
                enabled = true
            )
        )
        val futureSnoozeAt = System.currentTimeMillis() + 60_000L
        context.getSharedPreferences("pending_snoozes", Context.MODE_PRIVATE)
            .edit().putLong(snoozedOneShotId.toString(), futureSnoozeAt).commit()

        scheduler.rescheduleAllAlarms()

        assertFalse(
            "Expired one-shot without pending snooze should be disabled after rescheduling",
            repository.getAlarmById(expiredOneShotId)!!.enabled
        )
        assertTrue(
            "Expired one-shot with active future snooze must stay enabled",
            repository.getAlarmById(snoozedOneShotId)!!.enabled
        )
    }

    @Test
    fun disabledIntervalAlarmCanBeEditedWithoutReachabilityFalseError() = runBlocking {
        val db = AlarmDatabase.getInstance(context)
        val repository = AlarmRepositoryImpl(db.alarmDao(), db.alarmExceptionDao(), db.alarmPauseDao(), db.alarmHistoryDao())
        val settings = SettingsRepository(context)
        val scheduler = AlarmSchedulerImpl(context, repository)

        val id = repository.insertAlarm(
            Alarm(
                title = "Disabled interval",
                time = LocalTime.of(9, 0),
                enabled = false,
                intervalMinutes = 60,
                intervalAnchorMillis = System.currentTimeMillis(),
                quietHours = listOf(QuietHours(LocalTime.of(23, 0), LocalTime.of(8, 0)))
            )
        )

        withContext(Dispatchers.Main) {
            val vm = AddEditAlarmViewModel(id, repository, settings, scheduler)
            var attempts = 0
            while (vm.uiState.value.isLoading && attempts++ < 50) {
                kotlinx.coroutines.delay(20)
            }
            vm.onTitleChange("Updated disabled interval")
            vm.saveAlarm()
            attempts = 0
            while (!vm.uiState.value.isSaved && vm.uiState.value.errorMessage == null && attempts++ < 100) {
                kotlinx.coroutines.delay(20)
            }
            assertNull("Expected disabled interval save to succeed", vm.uiState.value.errorMessage)
            assertTrue(vm.uiState.value.isSaved)

            // Verify invalid interval still produces localized UiText.Resource error.
            val newVm = AddEditAlarmViewModel(null, repository, settings, scheduler)
            newVm.onIntervalModeChange(true)
            newVm.onIntervalDurationChange("0", "0")
            newVm.saveAlarm()
            attempts = 0
            while (newVm.uiState.value.errorMessage == null && attempts++ < 50) {
                kotlinx.coroutines.delay(20)
            }
            assertEquals(UiText.Resource(R.string.error_interval_range), newVm.uiState.value.errorMessage)
        }

        val updated = repository.getAlarmById(id)!!
        assertEquals("Updated disabled interval", updated.title)
        assertFalse(updated.enabled)
    }

    private fun runShell(cmd: String) {
        val pfd = instrumentation.uiAutomation.executeShellCommand(cmd)
        ParcelFileDescriptor.AutoCloseInputStream(pfd).use { input ->
            BufferedReader(InputStreamReader(input)).readText()
        }
    }
}
