package com.fehmicitiloglu.dailyalarm.ui.ringing

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.AlarmOff
import androidx.compose.material.icons.filled.Snooze
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fehmicitiloglu.dailyalarm.R
import com.fehmicitiloglu.dailyalarm.service.AlarmRingtoneService
import com.fehmicitiloglu.dailyalarm.data.repository.SettingsRepository
import com.fehmicitiloglu.dailyalarm.data.database.AlarmDatabase
import com.fehmicitiloglu.dailyalarm.data.repository.AlarmRepositoryImpl
import com.fehmicitiloglu.dailyalarm.domain.model.Alarm
import com.fehmicitiloglu.dailyalarm.receiver.AlarmActionReceiver
import com.fehmicitiloglu.dailyalarm.ui.theme.DailyAlarmTheme
import com.fehmicitiloglu.dailyalarm.ui.viewmodel.currentAppLocale
import com.fehmicitiloglu.dailyalarm.util.AppLocaleHelper
import java.time.format.DateTimeFormatter

class AlarmRingingActivity : ComponentActivity() {

    private var alarmId by mutableLongStateOf(-1L)

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocaleHelper.wrapContext(newBase))
    }

    override fun onResume() {
        super.onResume()
        SettingsRepository(applicationContext).refreshDeviceTimeFormat()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        alarmId = intent.getLongExtra(EXTRA_ALARM_ID, -1L)

        turnOnScreenAndShowOnLock()
        enableEdgeToEdge()

        setContent {
            val settings = remember { SettingsRepository(applicationContext) }
            val themeMode by settings.themeMode.collectAsState(initial = "SYSTEM")
            val use24Hour by settings.use24HourFormat.collectAsState(initial = android.text.format.DateFormat.is24HourFormat(this))
            val activeIds by AlarmRingtoneService.activeAlarmIds.collectAsState()
            LaunchedEffect(activeIds, alarmId) {
                if (alarmId !in activeIds) {
                    val nextActive = activeIds.lastOrNull()
                    if (nextActive != null) {
                        alarmId = nextActive
                    } else {
                        finish()
                    }
                }
            }
            DailyAlarmTheme(themeMode = themeMode) {
                var alarm by remember(alarmId) { mutableStateOf<Alarm?>(null) }

                LaunchedEffect(alarmId) {
                    if (alarmId != -1L) {
                        val db = AlarmDatabase.getInstance(applicationContext)
                        val repository = AlarmRepositoryImpl(
                            db.alarmDao(),
                            db.alarmExceptionDao(),
                            db.alarmPauseDao(),
                            db.alarmHistoryDao()
                        )
                        alarm = repository.getAlarmById(alarmId)?.let {
                            if (it.isInterval) it.copy(time = java.time.LocalTime.now()) else it
                        }
                    }
                }

                Scaffold(
                    modifier = Modifier.fillMaxSize()
                ) { innerPadding ->
                    AlarmRingingScreen(
                        alarm = alarm,
                        onSnoozeClick = {
                            snoozeAlarm()
                        },
                        onDismissClick = {
                            dismissAlarm()
                        },
                        modifier = Modifier.padding(innerPadding),
                        use24Hour = use24Hour
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        alarmId = intent.getLongExtra(EXTRA_ALARM_ID, -1L)
    }

    private fun turnOnScreenAndShowOnLock() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                        WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        val keyguardManager = getSystemService(KEYGUARD_SERVICE) as? KeyguardManager
        keyguardManager?.requestDismissKeyguard(this, null)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun snoozeAlarm() {
        val intent = Intent(this, AlarmActionReceiver::class.java).apply {
            action = AlarmActionReceiver.ACTION_SNOOZE
            putExtra(AlarmActionReceiver.EXTRA_ALARM_ID, alarmId)
        }
        sendBroadcast(intent)
    }

    private fun dismissAlarm() {
        val intent = Intent(this, AlarmActionReceiver::class.java).apply {
            action = AlarmActionReceiver.ACTION_DISMISS
            putExtra(AlarmActionReceiver.EXTRA_ALARM_ID, alarmId)
        }
        sendBroadcast(intent)
    }

    companion object {
        const val EXTRA_ALARM_ID = "extra_alarm_id"

        fun start(context: Context, alarmId: Long) {
            val intent = Intent(context, AlarmRingingActivity::class.java).apply {
                putExtra(EXTRA_ALARM_ID, alarmId)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            context.startActivity(intent)
        }
    }
}

@Composable
fun AlarmRingingScreen(
    alarm: Alarm?,
    onSnoozeClick: () -> Unit,
    onDismissClick: () -> Unit,
    modifier: Modifier = Modifier,
    use24Hour: Boolean = true
) {
    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.9f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )

    val locale = currentAppLocale()
    val timeString = alarm?.time?.format(DateTimeFormatter.ofPattern(if (use24Hour) "HH:mm" else "h:mm a", locale)) ?: "--:--"
    val defaultTitle = stringResource(R.string.default_alarm_title)
    val titleString = alarm?.title?.ifBlank { defaultTitle } ?: defaultTitle
    val snoozeMinutes = alarm?.snoozeDurationMinutes ?: 5

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(top = 40.dp)
        ) {
            Text(
                text = titleString,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = timeString,
                style = MaterialTheme.typography.displayLarge.copy(
                    fontSize = if (use24Hour) 72.sp else 52.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center
            )
        }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(200.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(160.dp)
                    .scale(pulseScale)
                    .background(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                        shape = CircleShape
                    )
            )
            Box(
                modifier = Modifier
                    .size(120.dp)
                    .background(
                        color = MaterialTheme.colorScheme.primary,
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Alarm,
                    contentDescription = stringResource(R.string.cd_ringing_alarm),
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(64.dp)
                )
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 32.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                FilledTonalButton(
                    onClick = onSnoozeClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Snooze,
                        contentDescription = stringResource(R.string.action_snooze)
                    )
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(text = stringResource(R.string.action_snooze_minutes, snoozeMinutes), fontSize = 16.sp)
                }

                Button(
                    onClick = onDismissClick,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.AlarmOff,
                        contentDescription = stringResource(R.string.cd_stop)
                    )
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(text = stringResource(R.string.action_dismiss), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
fun AlarmRingingScreenPreview() {
    DailyAlarmTheme {
        AlarmRingingScreen(
            alarm = null,
            onSnoozeClick = {},
            onDismissClick = {}
        )
    }
}
