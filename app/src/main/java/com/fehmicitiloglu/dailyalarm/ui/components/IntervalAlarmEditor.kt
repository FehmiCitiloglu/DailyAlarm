package com.fehmicitiloglu.dailyalarm.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import com.fehmicitiloglu.dailyalarm.R
import com.fehmicitiloglu.dailyalarm.domain.calculator.IntervalAlarmCalculator
import com.fehmicitiloglu.dailyalarm.domain.model.Alarm
import com.fehmicitiloglu.dailyalarm.domain.model.QuietHours
import com.fehmicitiloglu.dailyalarm.ui.viewmodel.AddEditAlarmUiState
import com.fehmicitiloglu.dailyalarm.ui.viewmodel.currentAppLocale
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IntervalAlarmEditor(
    state: AddEditAlarmUiState,
    onDurationChange: (String, String) -> Unit,
    onQuietEnabled: (Boolean) -> Unit,
    onQuietChange: (List<QuietHours>) -> Unit
) {
    var editing by remember { mutableStateOf<Pair<Int, Boolean>?>(null) }
    val locale = currentAppLocale()
    val timePattern = if (state.use24HourFormat) "HH:mm" else "h:mm a"
    val timeFormat = DateTimeFormatter.ofPattern(timePattern, locale)
    val previewDatePattern = stringResource(R.string.date_pattern_weekday_short)
    val previewFormat = DateTimeFormatter.ofPattern("$previewDatePattern · $timePattern", locale)

    editing?.let { (index, start) ->
        val window = state.quietHours.getOrNull(index)
        if (window != null) {
            val time = if (start) window.start else window.end
            val picker = key(index, start, state.use24HourFormat) {
                rememberTimePickerState(time.hour, time.minute, state.use24HourFormat)
            }
            AlertDialog(
                onDismissRequest = { editing = null },
                title = { Text(stringResource(if (start) R.string.quiet_hours_start_title else R.string.quiet_hours_end_title)) },
                text = { TimeInput(picker) },
                confirmButton = { TextButton(onClick = {
                    val selected = LocalTime.of(picker.hour, picker.minute)
                    onQuietChange(state.quietHours.mapIndexed { i, old ->
                        if (i != index) old else if (start) old.copy(start = selected) else old.copy(end = selected)
                    })
                    editing = null
                }) { Text(stringResource(R.string.action_done)) } },
                dismissButton = { TextButton(onClick = { editing = null }) { Text(stringResource(R.string.action_cancel)) } }
            )
        }
    }
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.label_repeat_every), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(state.intervalHours, { value ->
                    if (value.length <= 3 && value.all(Char::isDigit)) onDurationChange(value, state.intervalMinutes)
                }, label = { Text(stringResource(R.string.label_hours)) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(state.intervalMinutes, { value ->
                    if (value.length <= 2 && value.all(Char::isDigit)) onDurationChange(state.intervalHours, value)
                }, label = { Text(stringResource(R.string.label_minutes)) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true, modifier = Modifier.weight(1f))
            }
            Text(
                text = stringResource(R.string.interval_description),
                style = MaterialTheme.typography.bodyMedium
            )
            if (state.intervalAnchorMillis != null) {
                Text(
                    text = stringResource(R.string.interval_anchor_note),
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val quietToggleCd = stringResource(R.string.cd_quiet_hours_enabled)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.label_quiet_hours), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.label_quiet_hours_subtitle), style = MaterialTheme.typography.bodyMedium)
                }
                Switch(state.quietHoursEnabled, onQuietEnabled, modifier = Modifier.semantics { contentDescription = quietToggleCd })
            }
            if (state.quietHoursEnabled) {
                state.quietHours.forEachIndexed { index, quiet ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton({ editing = index to true }, Modifier.weight(1f)) {
                            Column { Text(stringResource(R.string.label_from), style = MaterialTheme.typography.labelSmall); Text(quiet.start.format(timeFormat)) }
                        }
                        OutlinedButton({ editing = index to false }, Modifier.weight(1f)) {
                            Column { Text(stringResource(R.string.label_until), style = MaterialTheme.typography.labelSmall); Text(quiet.end.format(timeFormat)) }
                        }
                        if (state.quietHours.size > 1) IconButton({ onQuietChange(state.quietHours.filterIndexed { i, _ -> i != index }) }) {
                            Icon(Icons.Outlined.Delete, stringResource(R.string.cd_remove_quiet_hours, index + 1))
                        }
                    }
                    if (quiet.start > quiet.end) Text(stringResource(R.string.quiet_hours_overnight), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (quiet.start == quiet.end) Text(stringResource(R.string.quiet_hours_same_error), color = MaterialTheme.colorScheme.error)
                }
                if (state.quietHours.size < 8) TextButton({
                    onQuietChange(state.quietHours + QuietHours(LocalTime.NOON, LocalTime.of(13, 0)))
                }) { Text(stringResource(R.string.action_add_exclusion_hours)) }
                val exampleTime = LocalTime.of(8, 0).format(timeFormat)
                Text(
                    text = stringResource(R.string.quiet_hours_end_note, exampleTime),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
    val preview = remember(state.intervalHours, state.intervalMinutes, state.quietHours, state.quietHoursEnabled, state.intervalAnchorMillis, state.use24HourFormat) {
        val hours = state.intervalHours.toIntOrNull() ?: 0
        val minutes = state.intervalMinutes.toIntOrNull() ?: 0
        val now = Instant.now()
        val alarm = Alarm(time = LocalTime.MIDNIGHT, intervalMinutes = hours * 60 + minutes,
            intervalAnchorMillis = state.intervalAnchorMillis ?: now.toEpochMilli(),
            quietHours = if (state.quietHoursEnabled) state.quietHours else emptyList())
        buildList {
            var after = now
            repeat(4) {
                val next = IntervalAlarmCalculator.nextInstant(alarm, after) ?: return@buildList
                add(next.atZone(ZoneId.systemDefault()))
                after = next
            }
        }
    }
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.label_upcoming_rings), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (preview.isEmpty()) Text(stringResource(R.string.quiet_hours_no_rings))
            preview.forEach { Text(it.format(previewFormat)) }
            Text(
                text = stringResource(R.string.quiet_hours_preview_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
