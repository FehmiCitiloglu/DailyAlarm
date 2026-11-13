package com.fehmicitiloglu.dailyalarm

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performScrollTo
import org.junit.Assert.assertTrue
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fehmicitiloglu.dailyalarm.data.database.AlarmDatabase
import com.fehmicitiloglu.dailyalarm.scheduler.AlarmSchedulerImpl
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AlarmNavigationTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Before fun clearAlarms() = runBlocking {
        com.fehmicitiloglu.dailyalarm.util.AppLocaleHelper.setSelectedLanguage(
            context,
            com.fehmicitiloglu.dailyalarm.util.AppLocaleHelper.LANGUAGE_SYSTEM
        )
        val database = AlarmDatabase.getInstance(context)
        database.alarmDao().getAllAlarms().first().forEach {
            AlarmSchedulerImpl(context).cancelAlarm(it.id)
        }
        database.clearAllTables()
        com.fehmicitiloglu.dailyalarm.data.repository.SettingsRepository(context).setUse24HourFormat(true)
    }

    @After fun cleanUp() = clearAlarms()

    @Test fun savingThenAddingAgainStartsWithFreshForm() {
        addOnceAlarm("First alarm")
        addOnceAlarm("Second alarm")
        val alarms = runBlocking { AlarmDatabase.getInstance(context).alarmDao().getAllAlarms().first() }
        assertEquals(setOf("First alarm", "Second alarm"), alarms.map { it.title }.toSet())
        alarms.forEach { assertNotNull(it.oneShotDate) }
    }

    @Test fun customIntervalCreatesOnlyOneAlarmAndKeepsQuietHours() {
        compose.onNodeWithText("Add alarm", useUnmergedTree = true).performClick()
        compose.onNodeWithText("Repeating interval").performClick()
        compose.onNodeWithText("Hours").performTextReplacement("3")
        compose.onNodeWithText("Minutes").performTextReplacement("0")
        androidx.test.espresso.Espresso.closeSoftKeyboard()
        captureScreenshot("interval-form")
        compose.onNodeWithText("Alarm name").performScrollTo().performTextInput("Codex intervals")
        compose.onNodeWithText("Save").performClick()
        compose.waitUntil(10_000) {
            runBlocking { AlarmDatabase.getInstance(context).alarmDao().getAllAlarms().first() }
                .any { it.title == "Codex intervals" }
        }
        val alarms = runBlocking { AlarmDatabase.getInstance(context).alarmDao().getAllAlarms().first() }
        assertEquals("No extra morning alarm may be inserted", 1, alarms.size)
        val alarm = alarms.single()
        assertEquals(180, alarm.intervalMinutes)
        assertNotNull(alarm.intervalAnchorMillis)
        assertEquals(java.time.LocalTime.of(23, 0), alarm.quietHours.single().start)
        assertEquals(java.time.LocalTime.of(8, 0), alarm.quietHours.single().end)
        assertTrue(alarm.repeatDays.isEmpty())
        compose.onNodeWithText("Every 3 h").assertExists()
        compose.onNodeWithText("I'm Awake").assertDoesNotExist()
        compose.onNodeWithText("Awake early today?").assertDoesNotExist()
        compose.onNodeWithText("YOUR NEXT ALARM").assertDoesNotExist()
        captureScreenshot("interval-list")
    }

    @Test fun customQuietHoursAndAdditionalWindowAreSaved() {
        compose.onNodeWithText("Add alarm", useUnmergedTree = true).performClick()
        compose.onNodeWithText("Repeating interval").performClick()
        compose.onNodeWithText("23:00").performScrollTo().performClick()
        compose.onNodeWithText("Quiet hours start").assertExists()
        compose.onNodeWithText("23").performTextReplacement("22")
        compose.onNodeWithText("Done").performClick()
        compose.onNodeWithText("08:00").performClick()
        compose.onNodeWithText("08").performTextReplacement("09")
        compose.onNodeWithText("Done").performClick()
        compose.onNodeWithText("Add exclusion hours").performScrollTo().performClick()
        compose.onNodeWithText("Alarm name").performScrollTo().performTextInput("Custom quiet windows")
        compose.onNodeWithText("Save").performClick()
        compose.waitUntil(10_000) {
            runBlocking { AlarmDatabase.getInstance(context).alarmDao().getAllAlarms().first() }
                .any { it.title == "Custom quiet windows" }
        }
        val saved = runBlocking { AlarmDatabase.getInstance(context).alarmDao().getAllAlarms().first().single() }
        assertEquals(2, saved.quietHours.size)
        assertEquals(java.time.LocalTime.of(22, 0), saved.quietHours[0].start)
        assertEquals(java.time.LocalTime.of(9, 0), saved.quietHours[0].end)
        assertEquals(java.time.LocalTime.NOON, saved.quietHours[1].start)
    }

    private fun captureScreenshot(name: String) {
        if (InstrumentationRegistry.getArguments().getString("captureScreenshots") != "true") return
        compose.waitForIdle()
        val directory = java.io.File(context.filesDir, "test-screenshots").apply { mkdirs() }
        val bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        java.io.File(directory, "$name.png").outputStream().use {
            requireNotNull(bitmap).compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    private fun addOnceAlarm(name: String) {
        compose.onNodeWithText("Add alarm", useUnmergedTree = true).performClick()
        compose.onNodeWithText("Add Alarm").assertExists()
        compose.onNodeWithText("Once").performClick()
        compose.onNodeWithText("Alarm name").performTextInput(name)
        compose.onNodeWithText("Save").performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("Add alarm", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() &&
                runBlocking { AlarmDatabase.getInstance(context).alarmDao().getAllAlarms().first() }
                    .any { it.title == name }
        }
    }
}
