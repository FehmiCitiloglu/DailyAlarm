package com.fehmicitiloglu.dailyalarm.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.fehmicitiloglu.dailyalarm.R
import com.fehmicitiloglu.dailyalarm.permissions.AlarmReadinessCard
import com.fehmicitiloglu.dailyalarm.ui.components.AlarmCard
import com.fehmicitiloglu.dailyalarm.ui.components.DisableConfirmDialog
import com.fehmicitiloglu.dailyalarm.ui.components.PauseDateDialog
import com.fehmicitiloglu.dailyalarm.ui.viewmodel.AlarmsViewModel
import com.fehmicitiloglu.dailyalarm.ui.viewmodel.UndoEvent
import com.fehmicitiloglu.dailyalarm.ui.viewmodel.asString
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
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    var alarmToDelete by remember { mutableStateOf<Long?>(null) }

    LaunchedEffect(uiState.errorMessage) {
        uiState.errorMessage?.let { message ->
            snackbarHostState.showSnackbar(message.asString(context))
            viewModel.clearError()
        }
    }

    alarmToDelete?.let { alarmId ->
        AlertDialog(
            onDismissRequest = { alarmToDelete = null },
            title = { Text(stringResource(R.string.delete_alarm_title)) },
            text = { Text(stringResource(R.string.delete_alarm_message_list)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteAlarm(alarmId)
                    alarmToDelete = null
                }) { Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { alarmToDelete = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    val currentContext by rememberUpdatedState(context)
    val undoLabel by rememberUpdatedState(stringResource(R.string.action_undo))
    LaunchedEffect(Unit) {
        viewModel.undoEvents.collectLatest { event ->
            when (event) {
                is UndoEvent.AlarmSkipped -> {
                    val result = snackbarHostState.showSnackbar(
                        message = event.message.asString(currentContext),
                        actionLabel = undoLabel,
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
    uiState.alarmToDisablePrompt?.let { alarm ->
        val nextDate = uiState.alarmItems
            .firstOrNull { it.alarmWithDetails.alarm.id == alarm.id }
            ?.nextOccurrence
            ?.toLocalDate()
        DisableConfirmDialog(
            alarm = alarm,
            onSkipToday = { viewModel.skipToday(alarm) },
            onDisableCompletely = { viewModel.toggleAlarm(alarm.id, false) },
            canSkipNext = !alarm.isOneShot && nextDate == LocalDate.now(),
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
                        text = stringResource(R.string.nav_alarms),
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
                text = { Text(stringResource(R.string.action_add_alarm)) }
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
        Icon(
            Icons.Outlined.Alarm,
            contentDescription = null,
            modifier = Modifier.size(72.dp),
            tint = MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.empty_alarms_title),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.empty_alarms_subtitle),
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
            Text(stringResource(R.string.empty_alarms_button))
        }
    }
}
