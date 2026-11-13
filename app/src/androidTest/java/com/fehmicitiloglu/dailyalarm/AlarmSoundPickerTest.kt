package com.fehmicitiloglu.dailyalarm

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fehmicitiloglu.dailyalarm.data.database.AlarmDatabase
import com.fehmicitiloglu.dailyalarm.data.repository.AlarmRepositoryImpl
import com.fehmicitiloglu.dailyalarm.data.repository.SettingsRepository
import com.fehmicitiloglu.dailyalarm.domain.model.Alarm
import com.fehmicitiloglu.dailyalarm.receiver.AlarmActionReceiver
import com.fehmicitiloglu.dailyalarm.receiver.AlarmReceiver
import com.fehmicitiloglu.dailyalarm.scheduler.AlarmSchedulerImpl
import com.fehmicitiloglu.dailyalarm.service.AlarmRingtoneService
import com.fehmicitiloglu.dailyalarm.util.AlarmSoundHelper
import com.fehmicitiloglu.dailyalarm.util.AppLocaleHelper
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalTime

@RunWith(AndroidJUnit4::class)
class AlarmSoundPickerTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context get() = instrumentation.targetContext

    @Before
    fun resetState(): Unit = runBlocking {
        AppLocaleHelper.setSelectedLanguage(context, AppLocaleHelper.LANGUAGE_SYSTEM)
        val db = AlarmDatabase.getInstance(context)
        db.alarmDao().getAllAlarms().first().forEach { AlarmSchedulerImpl(context).cancelAlarm(it.id) }
        db.clearAllTables()
        val settings = SettingsRepository(context)
        settings.clearUse24HourFormatOverride()
        settings.setDefaultSoundUri(null)
    }

    @After
    fun tearDown(): Unit = resetState()

    @Test
    fun selectingSilentSoundShowsNoVibrateWarningPersistsAndDisplaysSilentBadge() {
        AppLocaleHelper.setSelectedLanguage(context, AppLocaleHelper.LANGUAGE_EN)
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        try {
            compose.onNodeWithText("Add alarm", useUnmergedTree = true).performClick()

            compose.onNodeWithText("Alarm sound").performScrollTo().performClick()
            compose.onNodeWithText("Choose alarm sound").assertIsDisplayed()
            compose.onNodeWithText("Device alarm tones").assertIsDisplayed()
            compose.onNodeWithText("Choose audio file…").assertIsDisplayed()

            compose.onNodeWithText("Silent").performClick()
            compose.onNodeWithText("Done").performClick()

            compose.onNodeWithText("Silent").performScrollTo().assertIsDisplayed()
            compose.onNodeWithText("Vibration").performScrollTo().performClick()
            compose.onNodeWithText(
                "Sound is set to Silent and vibration is off — this alarm won't make sound or vibrate."
            ).performScrollTo().assertIsDisplayed()

            compose.onNodeWithText("Alarm name").performScrollTo().performTextInput("Quiet Focus")
            androidx.test.espresso.Espresso.closeSoftKeyboard()
            compose.onNodeWithText("Save").performClick()

            compose.waitUntil(timeoutMillis = 10_000L) {
                runBlocking {
                    AlarmDatabase.getInstance(context).alarmDao().getAllAlarms().first()
                }.any { it.title == "Quiet Focus" } &&
                    compose.onAllNodesWithText("Add Alarm").fetchSemanticsNodes().isEmpty() &&
                    compose.onAllNodesWithText("Silent").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("Silent").assertIsDisplayed()

            val savedAlarms = runBlocking {
                AlarmDatabase.getInstance(context).alarmDao().getAllAlarms().first()
            }
            val saved = savedAlarms.first { it.title == "Quiet Focus" }
            assertEquals(AlarmSoundHelper.SILENT_SOUND_URI, saved.soundUri)
            assertFalse(saved.vibrationEnabled)
        } finally {
            scenario.close()
        }
    }

    @Test
    fun settingsDefaultSoundIsInheritedByNewAlarmsInTurkishLocale() {
        AppLocaleHelper.setSelectedLanguage(context, AppLocaleHelper.LANGUAGE_TR)
        val defaultTitle = AlarmSoundHelper.getDefaultAlarmTitle(context)
        val deviceTones = AlarmSoundHelper.loadDeviceAlarmTones(context)
        val targetTone = deviceTones.take(2).firstOrNull { !it.title.equals(defaultTitle, ignoreCase = true) }
            ?: deviceTones.firstOrNull()

        val scenario = ActivityScenario.launch(MainActivity::class.java)
        try {
            compose.onNodeWithText("Ayarlar", useUnmergedTree = true).performClick()
            compose.onNodeWithText("Varsayılan Alarm Sesi").performScrollTo().performClick()

            compose.onNodeWithText("Alarm sesi seçin").assertIsDisplayed()
            compose.onNodeWithText("Ses dosyası seç…").assertIsDisplayed()

            if (targetTone != null) {
                compose.waitUntil(timeoutMillis = 5_000L) {
                    compose.onAllNodesWithText(targetTone.title).fetchSemanticsNodes().isNotEmpty()
                }
                compose.onNodeWithText(targetTone.title).performClick()
            } else {
                compose.onNodeWithText("Sessiz").performClick()
            }
            compose.onNodeWithText("Tamam").performClick()

            val expectedUri = targetTone?.uri ?: AlarmSoundHelper.SILENT_SOUND_URI
            val expectedLabel = targetTone?.title ?: "Sessiz"
            compose.waitUntil(timeoutMillis = 5_000L) {
                runBlocking { SettingsRepository(context).defaultSoundUri.first() == expectedUri } &&
                    compose.onAllNodesWithText(expectedLabel).fetchSemanticsNodes().isNotEmpty()
            }

            val storedDefault = runBlocking {
                SettingsRepository(context).defaultSoundUri.first()
            }
            assertEquals(expectedUri, storedDefault)

            compose.onAllNodesWithText("Alarmlar", useUnmergedTree = true).onFirst().performClick()
            compose.onNodeWithText("Alarm ekle", useUnmergedTree = true).performClick()

            compose.waitUntil(timeoutMillis = 5_000L) {
                compose.onAllNodesWithText(expectedLabel).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText(expectedLabel).performScrollTo().assertIsDisplayed()

            compose.onNodeWithText("Alarm adı").performScrollTo().performTextInput("Özel Ses")
            androidx.test.espresso.Espresso.closeSoftKeyboard()
            compose.onNodeWithText("Kaydet").performClick()
            compose.waitUntil(timeoutMillis = 10_000L) {
                runBlocking {
                    AlarmDatabase.getInstance(context).alarmDao().getAllAlarms().first()
                }.any { it.title == "Özel Ses" }
            }

            val savedAlarms = runBlocking {
                AlarmDatabase.getInstance(context).alarmDao().getAllAlarms().first()
            }
            val saved = savedAlarms.first { it.title == "Özel Ses" }
            assertEquals(expectedUri, saved.soundUri)
        } finally {
            scenario.close()
        }
    }

    @Test
    fun silentAlarmTriggersAndDismissesCleanlyInRingtoneService() = runBlocking {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            instrumentation.uiAutomation.grantRuntimePermission(
                context.packageName,
                Manifest.permission.POST_NOTIFICATIONS
            )
        }
        val db = AlarmDatabase.getInstance(context)
        val repo = AlarmRepositoryImpl(
            db.alarmDao(),
            db.alarmExceptionDao(),
            db.alarmPauseDao(),
            db.alarmHistoryDao()
        )
        val alarmId = repo.insertAlarm(
            Alarm(
                title = "Silent Trigger",
                time = LocalTime.now().plusMinutes(1).withSecond(0).withNano(0),
                enabled = true,
                soundUri = AlarmSoundHelper.SILENT_SOUND_URI,
                vibrationEnabled = false
            )
        )

        val scenario = ActivityScenario.launch(MainActivity::class.java)
        try {
            val triggerIntent = Intent(context, AlarmReceiver::class.java).apply {
                action = AlarmReceiver.ACTION_TRIGGER_ALARM
                putExtra(AlarmReceiver.EXTRA_ALARM_ID, alarmId)
                putExtra(AlarmReceiver.EXTRA_TRIGGER_AT, System.currentTimeMillis())
            }
            context.sendBroadcast(triggerIntent)

            val started = withTimeoutOrNull(5_000L) {
                while (alarmId !in AlarmRingtoneService.activeAlarmIds.value) {
                    delay(50)
                }
                true
            } ?: false
            assertTrue("Silent alarm should activate AlarmRingtoneService cleanly", started)

            context.sendBroadcast(
                Intent(context, AlarmActionReceiver::class.java).apply {
                    action = AlarmActionReceiver.ACTION_DISMISS
                    putExtra(AlarmActionReceiver.EXTRA_ALARM_ID, alarmId)
                }
            )

            val stopped = withTimeoutOrNull(5_000L) {
                while (alarmId in AlarmRingtoneService.activeAlarmIds.value) {
                    delay(50)
                }
                true
            } ?: false
            assertTrue("Dismissing silent alarm must deactivate AlarmRingtoneService", stopped)
        } finally {
            scenario.close()
        }
    }
}
