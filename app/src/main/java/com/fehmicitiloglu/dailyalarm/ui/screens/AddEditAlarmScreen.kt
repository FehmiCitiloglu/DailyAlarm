package com.fehmicitiloglu.dailyalarm.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import com.fehmicitiloglu.dailyalarm.ui.components.AlarmSoundPickerDialog
import com.fehmicitiloglu.dailyalarm.ui.components.AlarmSoundSettingRow
import com.fehmicitiloglu.dailyalarm.ui.components.IntervalAlarmEditor
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimeInput
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fehmicitiloglu.dailyalarm.R
import com.fehmicitiloglu.dailyalarm.ui.viewmodel.AddEditAlarmViewModel
import com.fehmicitiloglu.dailyalarm.ui.viewmodel.RepeatPreset
import com.fehmicitiloglu.dailyalarm.ui.viewmodel.asString
import com.fehmicitiloglu.dailyalarm.ui.viewmodel.currentAppLocale
import com.fehmicitiloglu.dailyalarm.util.AlarmSoundHelper
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.format.TextStyle
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddEditAlarmScreen(
    viewModel: AddEditAlarmViewModel,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsState()
    var showDeleteConfirmation by remember { mutableStateOf(false) }
    var showSoundPicker by remember { mutableStateOf(false) }
    var useKeyboard by remember { mutableStateOf(false) }

    if (showSoundPicker) {
        AlarmSoundPickerDialog(
            currentSoundUri = uiState.soundUri,
            onSoundSelected = { uri ->
                viewModel.onSoundUriChange(uri)
                showSoundPicker = false
            },
            onDismiss = { showSoundPicker = false }
        )
    }

    if (showDeleteConfirmation) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirmation = false },
            title = { Text(stringResource(R.string.delete_alarm_title)) },
            text = { Text(stringResource(R.string.delete_alarm_message_edit)) },
            confirmButton = { TextButton(onClick = {
                showDeleteConfirmation = false
                viewModel.deleteAlarm()
            }) { Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { showDeleteConfirmation = false }) { Text(stringResource(R.string.action_cancel)) } }
        )
    }

    LaunchedEffect(uiState.isSaved, uiState.isDeleted) {
        if (uiState.isSaved || uiState.isDeleted) {
            onNavigateBack()
        }
    }

    if (uiState.isLoading) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    val initialTime = uiState.selectedTime
    val timePickerState = key(uiState.use24HourFormat) {
        rememberTimePickerState(
            initialHour = initialTime.hour,
            initialMinute = initialTime.minute,
            is24Hour = uiState.use24HourFormat
        )
    }

    LaunchedEffect(timePickerState.hour, timePickerState.minute) {
        viewModel.onTimeChange(LocalTime.of(timePickerState.hour, timePickerState.minute))
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(if (uiState.alarmId == null) R.string.title_add_alarm else R.string.title_edit_alarm),
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                    }
                },
                actions = {
                    TextButton(
                        onClick = { viewModel.saveAlarm() },
                        enabled = !uiState.isSaving
                    ) {
                        Text(
                            text = stringResource(if (uiState.isSaving) R.string.action_saving else R.string.action_save),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FilterChip(selected = !uiState.intervalMode, onClick = { viewModel.onIntervalModeChange(false) },
                    label = { Text(stringResource(R.string.mode_at_time)) }, modifier = Modifier.weight(1f))
                FilterChip(selected = uiState.intervalMode, onClick = { viewModel.onIntervalModeChange(true) },
                    label = { Text(stringResource(R.string.mode_repeating_interval)) }, modifier = Modifier.weight(1f))
            }
            // Alarm Title / Name
            OutlinedTextField(
                value = uiState.title,
                onValueChange = { viewModel.onTitleChange(it) },
                label = { Text(stringResource(R.string.label_alarm_name)) },
                placeholder = { Text(stringResource(if (uiState.intervalMode) R.string.placeholder_interval_name else R.string.placeholder_clock_name)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            )


            if (uiState.intervalMode) {
                IntervalAlarmEditor(uiState, viewModel::onIntervalDurationChange,
                    viewModel::onQuietHoursEnabled, viewModel::onQuietHoursChange)
            } else {
            // Material 3 Time Picker
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                )
            ) {
                BoxWithConstraints(
                    modifier = Modifier
                        .padding(vertical = 20.dp, horizontal = 8.dp)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    val compact = maxWidth < 320.dp || LocalConfiguration.current.fontScale > 1.2f
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        if (useKeyboard || compact) {
                            TimeInput(state = timePickerState)
                        } else {
                            TimePicker(state = timePickerState)
                        }
                        if (!compact) {
                            TextButton(onClick = { useKeyboard = !useKeyboard }) {
                                Text(stringResource(if (useKeyboard) R.string.action_use_clock_dial else R.string.action_type_time))
                            }
                        }
                    }
                }
            }

            }
            uiState.errorMessage?.let { message ->
                Text(message.asString(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            }

            if (!uiState.intervalMode) {
            // Repeat Preset & Custom Day Selection
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = stringResource(R.string.label_repeat_days),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = uiState.repeatDays.size == 7,
                            onClick = { viewModel.onRepeatPresetSelected(RepeatPreset.EVERY_DAY) },
                            label = { Text(stringResource(R.string.repeat_every_day)) }
                        )
                        FilterChip(
                            selected = uiState.repeatDays == setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY),
                            onClick = { viewModel.onRepeatPresetSelected(RepeatPreset.WEEKDAYS) },
                            label = { Text(stringResource(R.string.repeat_weekdays)) }
                        )
                        FilterChip(
                            selected = uiState.repeatDays == setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY),
                            onClick = { viewModel.onRepeatPresetSelected(RepeatPreset.WEEKENDS) },
                            label = { Text(stringResource(R.string.repeat_weekends)) }
                        )
                        FilterChip(
                            selected = uiState.repeatDays.isEmpty(),
                            onClick = { viewModel.onRepeatPresetSelected(RepeatPreset.NONE) },
                            label = { Text(stringResource(R.string.repeat_once)) }
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Individual Days Selection
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        DayOfWeek.entries.forEach { day ->
                            val isSelected = uiState.repeatDays.contains(day)
                            DaySelectorChip(
                                day = day,
                                isSelected = isSelected,
                                onClick = { viewModel.onRepeatDayToggle(day) }
                            )
                        }
                    }
                }
            }

            }
            // Snooze Duration & Vibration Controls
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(R.string.label_snooze_duration),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = stringResource(R.string.duration_minutes_full, uiState.snoozeDurationMinutes),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        Slider(
                            value = uiState.snoozeDurationMinutes.toFloat(),
                            onValueChange = { viewModel.onSnoozeDurationChange(it.roundToInt()) },
                            valueRange = 5f..30f,
                            steps = 4
                        )
                    }

                    HorizontalDivider()

                    AlarmSoundSettingRow(
                        label = stringResource(R.string.label_alarm_sound),
                        soundUri = uiState.soundUri,
                        onClick = { showSoundPicker = true }
                    )

                    HorizontalDivider()

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .toggleable(
                                value = uiState.vibrationEnabled,
                                role = Role.Switch,
                                onValueChange = { viewModel.onVibrationToggle(it) }
                            )
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.label_vibration),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = stringResource(R.string.label_vibration_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Switch(
                            checked = uiState.vibrationEnabled,
                            onCheckedChange = null
                        )
                    }

                    if (AlarmSoundHelper.isSilentSound(uiState.soundUri) && !uiState.vibrationEnabled) {
                        Text(
                            text = stringResource(R.string.sound_silent_no_vibrate_warning),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            // Delete Button if Editing
            if (uiState.alarmId != null) {
                Button(
                    onClick = { showDeleteConfirmation = true },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Outlined.Delete, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.action_delete_alarm))
                }
            }
        }
    }
}

@Composable
fun DaySelectorChip(
    day: DayOfWeek,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val locale = currentAppLocale()
    val shortName = day.getDisplayName(TextStyle.SHORT, locale)
    val fullName = day.getDisplayName(TextStyle.FULL, locale)
    Surface(
        modifier = modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .semantics { contentDescription = fullName }
            .toggleable(value = isSelected, role = Role.Checkbox, onValueChange = { onClick() }),
        shape = CircleShape,
        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
        contentColor = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = shortName,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}
