package com.fehmicitiloglu.dailyalarm.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.fehmicitiloglu.dailyalarm.ui.components.AlarmCard
import com.fehmicitiloglu.dailyalarm.ui.components.DisableConfirmDialog
import com.fehmicitiloglu.dailyalarm.ui.components.ImAwakeDialog
import com.fehmicitiloglu.dailyalarm.ui.components.PauseDateDialog
import com.fehmicitiloglu.dailyalarm.ui.viewmodel.AlarmsViewModel
import com.fehmicitiloglu.dailyalarm.ui.viewmodel.UndoEvent
import com.fehmicitiloglu.dailyalarm.permissions.AlarmReadinessCard
import kotlinx.coroutines.flow.collectLatest
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlarmsScreen(
    viewModel: AlarmsViewModel,
    onAddAlarmClick: () -> Unit,
    onEditAlarmClick: (alarmId: Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    var alarmToDelete by remember { mutableStateOf<Long?>(null) }

    LaunchedEffect(uiState.errorMessage) {
        uiState.errorMessage?.let { message ->
            snackbarHostState.showSnackbar(message)
            viewModel.clearError()
        }
    }

    alarmToDelete?.let { alarmId ->
        AlertDialog(
            onDismissRequest = { alarmToDelete = null },
            title = { Text("Delete alarm?") },
            text = { Text("This removes the alarm and its skip and pause rules.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteAlarm(alarmId)
                    alarmToDelete = null
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { alarmToDelete = null }) { Text("Cancel") } }
        )
    }

    LaunchedEffect(Unit) {
        viewModel.undoEvents.collectLatest { event ->
            when (event) {
                is UndoEvent.AlarmSkipped -> {
                    val result = snackbarHostState.showSnackbar(
                        message = event.message,
                        actionLabel = "Undo",
                        duration = SnackbarDuration.Short
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        viewModel.undoSkip(event.alarmId, event.skippedDate)
                    }
                }
            }
        }
    }

    // Dialogs
    if (uiState.showImAwakeDialog) {
        val today = LocalDate.now()
        val upcomingTodayItems = uiState.alarmItems.filter {
            it.alarmWithDetails.alarm.enabled &&
            it.nextOccurrence?.toLocalDate() == today
        }
        ImAwakeDialog(
            upcomingTodayItems = upcomingTodayItems,
            onActionSelected = { action -> viewModel.handleImAwakeAction(action) },
            onDismiss = { viewModel.dismissImAwakeDialog() }
        )
    }

    uiState.alarmToDisablePrompt?.let { alarm ->
        DisableConfirmDialog(
            alarm = alarm,
            onSkipToday = { viewModel.skipNextOccurrence(alarm) },
            onDisableCompletely = { viewModel.toggleAlarm(alarm.id, false) },
            canSkipNext = uiState.alarmItems.firstOrNull { it.alarmWithDetails.alarm.id == alarm.id }?.nextOccurrence != null,
            onDismiss = { viewModel.dismissDisablePrompt() }
        )
    }

    uiState.alarmToPausePrompt?.let { alarm ->
        PauseDateDialog(
            alarm = alarm,
            onPauseConfirm = { endDate -> viewModel.pauseUntil(alarm.id, endDate) },
            onDismiss = { viewModel.dismissPausePrompt() }
        )
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Alarms",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.headlineMedium
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAddAlarmClick,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("Add alarm") }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when {
                uiState.isLoading -> {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                }
                uiState.alarmItems.isEmpty() -> {
                    Column {
                        AlarmReadinessCard(Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
                        EmptyAlarmsView(onAddAlarmClick = onAddAlarmClick)
                    }
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 100.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        item { AlarmReadinessCard() }
                        item {
                            val nextAlarm = uiState.alarmItems.firstOrNull { it.nextOccurrence != null }
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(24.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                            ) {
                                Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("YOUR NEXT ALARM", style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer)
                                    Text(nextAlarm?.formattedTime ?: "A quiet morning",
                                        style = MaterialTheme.typography.displayMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer)
                                    Text(nextAlarm?.formattedNextOccurrence?.removePrefix("Next: ")
                                        ?: "Turn on an alarm whenever you need one.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer)
                                }
                            }
                        }
                        if (uiState.alarmItems.any { it.nextOccurrence?.toLocalDate() == LocalDate.now() }) {
                            item { ImAwakeHeaderBanner(onImAwakeClick = { viewModel.showImAwakeDialog() }) }
                        }

                        items(
                            items = uiState.alarmItems,
                            key = { it.alarmWithDetails.alarm.id }
                        ) { itemState ->
                            val alarm = itemState.alarmWithDetails.alarm
                            AlarmCard(
                                itemState = itemState,
                                onToggle = { enabled ->
                                    viewModel.onToggleAlarmRequest(alarm, enabled)
                                },
                                onSkipToday = { viewModel.skipToday(alarm) },
                                onSkipNext = { viewModel.skipNextOccurrence(alarm) },
                                onRestore = {
                                    val date = itemState.todaySkippedDate ?: LocalDate.now()
                                    viewModel.undoSkip(alarm.id, date)
                                },
                                onPause = { viewModel.openPausePrompt(alarm) },
                                onClearPause = { viewModel.clearPauses(alarm.id) },
                                onEdit = { onEditAlarmClick(alarm.id) },
                                onDelete = { alarmToDelete = alarm.id }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ImAwakeHeaderBanner(
    onImAwakeClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer
        )
    ) {
        Column(
            modifier = Modifier
                .padding(16.dp)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column {
                Text(
                    text = "Awake early today?",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onTertiaryContainer
                )
                Text(
                    text = "Skip your next alarm without changing your routine.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.8f)
                )
            }
            Button(
                onClick = onImAwakeClick,
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("I'm Awake")
            }
        }
    }
}

@Composable
fun EmptyAlarmsView(
    onAddAlarmClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(Icons.Outlined.Alarm, contentDescription = null,
            modifier = Modifier.size(72.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "No Alarms Set",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Tap the button below to set your daily alarm.",
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(24.dp))
        Button(
            onClick = onAddAlarmClick,
            shape = RoundedCornerShape(12.dp)
        ) {
            Icon(Icons.Default.Add, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Add Your First Alarm")
        }
    }
}
