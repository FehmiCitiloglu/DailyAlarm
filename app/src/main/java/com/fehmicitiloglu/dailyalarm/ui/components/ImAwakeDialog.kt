package com.fehmicitiloglu.dailyalarm.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fehmicitiloglu.dailyalarm.ui.viewmodel.AlarmItemUiState
import com.fehmicitiloglu.dailyalarm.ui.viewmodel.ImAwakeAction
import java.time.LocalTime

@Composable
fun ImAwakeDialog(
    upcomingTodayItems: List<AlarmItemUiState>,
    onActionSelected: (ImAwakeAction) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Already awake?",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(Modifier.heightIn(max = 260.dp).verticalScroll(rememberScrollState())) {
                if (upcomingTodayItems.isEmpty()) {
                    Text(
                        text = "You don't have any upcoming alarms scheduled for today.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                } else {
                    Text(
                        text = "Upcoming alarms today:",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    upcomingTodayItems.forEach { item ->
                        val alarm = item.alarmWithDetails.alarm
                        val nameStr = if (alarm.title.isNotBlank()) alarm.title else "Alarm"
                        Text(
                            text = "• ${item.formattedTime} - $nameStr",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "What would you like to do?",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        },
        confirmButton = {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
                if (upcomingTodayItems.isNotEmpty()) {
                    Button(
                        onClick = { onActionSelected(ImAwakeAction.SKIP_TODAY_NEXT) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Skip Today's Next Alarm")
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    if (upcomingTodayItems.any { it.alarmWithDetails.alarm.time.isBefore(LocalTime.NOON) }) {
                      OutlinedButton(
                        onClick = { onActionSelected(ImAwakeAction.SKIP_UNTIL_NOON) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Skip All Alarms Until Noon")
                    }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                }

                TextButton(
                    onClick = { onActionSelected(ImAwakeAction.KEEP_ALARMS) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (upcomingTodayItems.isEmpty()) "Done" else "Keep alarms active")
                }
            }
        },
        dismissButton = null
    )
}
