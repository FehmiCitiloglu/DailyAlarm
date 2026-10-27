package com.fehmicitiloglu.dailyalarm

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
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
        val database = AlarmDatabase.getInstance(context)
        database.alarmDao().getAllAlarms().first().forEach {
            AlarmSchedulerImpl(context).cancelAlarm(it.id)
        }
        database.clearAllTables()
    }

    @After fun cleanUp() = clearAlarms()

    @Test fun savingThenAddingAgainStartsWithFreshForm() {
        addOnceAlarm("First alarm")
        addOnceAlarm("Second alarm")
        val alarms = runBlocking { AlarmDatabase.getInstance(context).alarmDao().getAllAlarms().first() }
        assertEquals(setOf("First alarm", "Second alarm"), alarms.map { it.title }.toSet())
        alarms.forEach { assertNotNull(it.oneShotDate) }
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
