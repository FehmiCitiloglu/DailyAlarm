package com.fehmicitiloglu.dailyalarm.permissions

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.fehmicitiloglu.dailyalarm.R
import com.fehmicitiloglu.dailyalarm.notification.AlarmNotificationHelper

/** Reflects system access again when returning from Android's settings. */
@Composable
fun AlarmReadinessCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val manager = remember { context.getSystemService(NotificationManager::class.java) }
    fun notificationsEnabled(): Boolean =
        NotificationManagerCompat.from(context).areNotificationsEnabled() &&
            manager.getNotificationChannel(AlarmNotificationHelper.ALARM_CHANNEL_ID)
                ?.importance != NotificationManager.IMPORTANCE_NONE
    fun exactEnabled(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
        context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
    fun fullScreenEnabled(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE ||
        manager.canUseFullScreenIntent()

    var notifications by remember { mutableStateOf(notificationsEnabled()) }
    var exact by remember { mutableStateOf(exactEnabled()) }
    var fullScreen by remember { mutableStateOf(fullScreenEnabled()) }
    val preferences = remember { context.getSharedPreferences("permission_setup", android.content.Context.MODE_PRIVATE) }
    var notificationRequested by rememberSaveable {
        mutableStateOf(preferences.getBoolean("notification_requested", false))
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        notifications = notificationsEnabled()
    }
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                notifications = notificationsEnabled()
                exact = exactEnabled()
                fullScreen = fullScreenEnabled()
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    if (notifications && exact && fullScreen) return

    fun openSettings(action: String, packageUri: Boolean = false) {
        val intent = Intent(action).apply {
            if (packageUri) data = Uri.parse("package:${context.packageName}")
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        }
        runCatching { context.startActivity(intent) }.onFailure {
            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:${context.packageName}")))
        }
    }
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.readiness_title), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.readiness_subtitle),
                style = MaterialTheme.typography.bodyMedium
            )
            if (!exact && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) TextButton(onClick = {
                openSettings(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, true)
            }) { Text(stringResource(R.string.readiness_exact)) }
            if (!notifications) TextButton(onClick = {
                if (!notificationRequested && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    !NotificationManagerCompat.from(context).areNotificationsEnabled() &&
                    context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
                    android.content.pm.PackageManager.PERMISSION_GRANTED) {
                    notificationRequested = true
                    preferences.edit().putBoolean("notification_requested", true).apply()
                    launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else openSettings(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            }) { Text(stringResource(R.string.readiness_notifications)) }
            if (!fullScreen && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) TextButton(onClick = {
                openSettings(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, true)
            }) { Text(stringResource(R.string.readiness_fullscreen)) }
        }
    }
}
