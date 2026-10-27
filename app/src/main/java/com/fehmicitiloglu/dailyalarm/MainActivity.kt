package com.fehmicitiloglu.dailyalarm

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.fehmicitiloglu.dailyalarm.data.repository.SettingsRepository
import com.fehmicitiloglu.dailyalarm.scheduler.AlarmSchedulerImpl
import kotlinx.coroutines.launch
import com.fehmicitiloglu.dailyalarm.ui.navigation.AddEditAlarmNavKey
import com.fehmicitiloglu.dailyalarm.ui.navigation.AlarmsNavKey
import com.fehmicitiloglu.dailyalarm.ui.navigation.SettingsNavKey
import com.fehmicitiloglu.dailyalarm.ui.navigation.UpcomingNavKey
import com.fehmicitiloglu.dailyalarm.ui.screens.AddEditAlarmScreen
import com.fehmicitiloglu.dailyalarm.ui.screens.AlarmsScreen
import com.fehmicitiloglu.dailyalarm.ui.screens.SettingsScreen
import com.fehmicitiloglu.dailyalarm.ui.screens.UpcomingTimelineScreen
import com.fehmicitiloglu.dailyalarm.ui.theme.DailyAlarmTheme
import com.fehmicitiloglu.dailyalarm.ui.viewmodel.AddEditAlarmViewModel
import com.fehmicitiloglu.dailyalarm.ui.viewmodel.AlarmsViewModel
import com.fehmicitiloglu.dailyalarm.ui.viewmodel.AppViewModelFactory
import com.fehmicitiloglu.dailyalarm.ui.viewmodel.SettingsViewModel
import com.fehmicitiloglu.dailyalarm.ui.viewmodel.UpcomingTimelineViewModel

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val settingsRepo = remember { SettingsRepository(applicationContext) }
            val themeMode by settingsRepo.themeMode.collectAsState(initial = "SYSTEM")

            DailyAlarmTheme(themeMode = themeMode) {
                MainAppScreen()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Reconcile restored data and access changes after returning from system settings.
        lifecycleScope.launch {
            runCatching { AlarmSchedulerImpl(applicationContext).rescheduleAllAlarms() }
                .onFailure { Log.e("DailyAlarm", "Unable to restore alarm schedules", it) }
        }
    }
}

@Composable
fun MainAppScreen() {
    val context = LocalContext.current
    val backStack = rememberNavBackStack(AlarmsNavKey)

    val currentRoute: NavKey = backStack.lastOrNull() ?: AlarmsNavKey
    val currentTopLevelTab = when (currentRoute) {
        is AddEditAlarmNavKey -> AlarmsNavKey
        UpcomingNavKey -> UpcomingNavKey
        SettingsNavKey -> SettingsNavKey
        else -> AlarmsNavKey
    }

    val entryProvider = entryProvider {
        entry<AlarmsNavKey> {
            val factory = remember { AppViewModelFactory(context) }
            val vm: AlarmsViewModel = viewModel(factory = factory)
            AlarmsScreen(
                viewModel = vm,
                onAddAlarmClick = { backStack.add(AddEditAlarmNavKey(null)) },
                onEditAlarmClick = { id -> backStack.add(AddEditAlarmNavKey(id)) }
            )
        }
        entry<UpcomingNavKey> {
            val factory = remember { AppViewModelFactory(context) }
            val vm: UpcomingTimelineViewModel = viewModel(factory = factory)
            UpcomingTimelineScreen(viewModel = vm)
        }
        entry<SettingsNavKey> {
            val factory = remember { AppViewModelFactory(context) }
            val vm: SettingsViewModel = viewModel(factory = factory)
            SettingsScreen(viewModel = vm)
        }
        entry<AddEditAlarmNavKey> { key ->
            val factory = remember(key.alarmId) { AppViewModelFactory(context, key.alarmId) }
            val vm: AddEditAlarmViewModel = viewModel(
                key = "add_edit_${key.alarmId ?: 0L}",
                factory = factory
            )
            AddEditAlarmScreen(
                viewModel = vm,
                onNavigateBack = {
                    if (backStack.size > 1) {
                        backStack.removeAt(backStack.lastIndex)
                    }
                }
            )
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        bottomBar = {
            if (currentRoute !is AddEditAlarmNavKey) {
                NavigationBar {
                    NavigationBarItem(
                        selected = currentTopLevelTab == AlarmsNavKey,
                        onClick = {
                            backStack.clear()
                            backStack.add(AlarmsNavKey)
                        },
                        icon = { Icon(Icons.Default.Alarm, contentDescription = "Alarms") },
                        label = { Text("Alarms") }
                    )
                    NavigationBarItem(
                        selected = currentTopLevelTab == UpcomingNavKey,
                        onClick = {
                            backStack.clear()
                            backStack.add(UpcomingNavKey)
                        },
                        icon = { Icon(Icons.Default.CalendarToday, contentDescription = "Upcoming") },
                        label = { Text("Upcoming") }
                    )
                    NavigationBarItem(
                        selected = currentTopLevelTab == SettingsNavKey,
                        onClick = {
                            backStack.clear()
                            backStack.add(SettingsNavKey)
                        },
                        icon = { Icon(Icons.Default.Settings, contentDescription = "Settings") },
                        label = { Text("Settings") }
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding())
                .consumeWindowInsets(PaddingValues(bottom = innerPadding.calculateBottomPadding()))
        ) {
            NavDisplay(
                entryDecorators = listOf(
                    rememberSaveableStateHolderNavEntryDecorator(),
                    rememberViewModelStoreNavEntryDecorator()
                ),
                backStack = backStack,
                onBack = {
                    if (backStack.size > 1) {
                        backStack.removeAt(backStack.lastIndex)
                    }
                },
                entryProvider = entryProvider
            )
        }
    }
}
