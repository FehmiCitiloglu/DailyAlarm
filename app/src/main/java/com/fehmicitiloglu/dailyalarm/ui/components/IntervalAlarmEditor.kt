package com.fehmicitiloglu.dailyalarm.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import com.fehmicitiloglu.dailyalarm.domain.calculator.IntervalAlarmCalculator
import com.fehmicitiloglu.dailyalarm.domain.model.Alarm
import com.fehmicitiloglu.dailyalarm.domain.model.QuietHours
import com.fehmicitiloglu.dailyalarm.ui.viewmodel.AddEditAlarmUiState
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
    val timeFormat = DateTimeFormatter.ofPattern(if (state.use24HourFormat) "HH:mm" else "h:mm a")
    editing?.let { (index, start) ->
        val window = state.quietHours.getOrNull(index)
        if (window != null) {
            val time = if (start) window.start else window.end
            val picker = key(index, start) { rememberTimePickerState(time.hour, time.minute, state.use24HourFormat) }
            AlertDialog(
                onDismissRequest = { editing = null },
                title = { Text(if (start) "Quiet hours start" else "Quiet hours end") },
                text = { TimeInput(picker) },
                confirmButton = { TextButton(onClick = {
                    val selected = LocalTime.of(picker.hour, picker.minute)
                    onQuietChange(state.quietHours.mapIndexed { i, old ->
                        if (i != index) old else if (start) old.copy(start = selected) else old.copy(end = selected)
                    })
                    editing = null
                }) { Text("Done") } },
                dismissButton = { TextButton(onClick = { editing = null }) { Text("Cancel") } }
            )
        }
    }
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Repeat every", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(state.intervalHours, { value ->
                    if (value.length <= 3 && value.all(Char::isDigit)) onDurationChange(value, state.intervalMinutes)
                }, label = { Text("Hours") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(state.intervalMinutes, { value ->
                    if (value.length <= 2 && value.all(Char::isDigit)) onDurationChange(state.intervalHours, value)
                }, label = { Text("Minutes") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true, modifier = Modifier.weight(1f))
            }
            Text("The first alarm rings one full interval after saving. Skipped hours never shift the repeating rhythm.",
                style = MaterialTheme.typography.bodyMedium)
            if (state.intervalAnchorMillis != null) Text("This alarm keeps its original starting point when you edit its name or quiet hours.",
                style = MaterialTheme.typography.bodySmall)
        }
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Quiet hours", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text("Don't ring during these daily hours", style = MaterialTheme.typography.bodyMedium)
                }
                Switch(state.quietHoursEnabled, onQuietEnabled, modifier = Modifier.semantics { contentDescription = "Quiet hours enabled" })
            }
            if (state.quietHoursEnabled) {
                state.quietHours.forEachIndexed { index, quiet ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton({ editing = index to true }, Modifier.weight(1f)) {
                            Column { Text("From", style = MaterialTheme.typography.labelSmall); Text(quiet.start.format(timeFormat)) }
                        }
                        OutlinedButton({ editing = index to false }, Modifier.weight(1f)) {
                            Column { Text("Until", style = MaterialTheme.typography.labelSmall); Text(quiet.end.format(timeFormat)) }
                        }
                        if (state.quietHours.size > 1) IconButton({ onQuietChange(state.quietHours.filterIndexed { i, _ -> i != index }) }) {
                            Icon(Icons.Outlined.Delete, "Remove quiet hours ${index + 1}")
                        }
                    }
                    if (quiet.start > quiet.end) Text("Continues into the next morning", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (quiet.start == quiet.end) Text("Start and end must be different", color = MaterialTheme.colorScheme.error)
                }
                if (state.quietHours.size < 8) TextButton({
                    onQuietChange(state.quietHours + QuietHours(LocalTime.NOON, LocalTime.of(13, 0)))
                }) { Text("Add exclusion hours") }
                Text("The end time is allowed: an alarm at 08:00 can ring when quiet hours end at 08:00.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    val preview = remember(state.intervalHours, state.intervalMinutes, state.quietHours, state.quietHoursEnabled, state.intervalAnchorMillis) {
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
            Text("Upcoming rings", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (preview.isEmpty()) Text("No rings outside these exclusions. Adjust the interval or quiet hours.")
            preview.forEach { Text(it.format(DateTimeFormatter.ofPattern(if (state.use24HourFormat) "EEE, MMM d · HH:mm" else "EEE, MMM d · h:mm a"))) }
            Text("Exclusions skip matching rings. The next allowed ring stays on the original interval.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
