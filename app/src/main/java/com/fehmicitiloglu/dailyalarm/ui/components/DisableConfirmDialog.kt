package com.fehmicitiloglu.dailyalarm.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import com.fehmicitiloglu.dailyalarm.domain.model.Alarm

@Composable
fun DisableConfirmDialog(
    alarm: Alarm,
    onSkipToday: () -> Unit,
    onDisableCompletely: () -> Unit,
    onDismiss: () -> Unit,
    canSkipNext: Boolean = true
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Disable Alarm?",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column {
                val nameStr = if (alarm.title.isNotBlank()) "\"${alarm.title}\"" else "this alarm"
                Text(
                    text = if (canSkipNext) "Turn off $nameStr, or skip its next occurrence and keep your repeating schedule?"
                        else "Turn off $nameStr? You can enable it again whenever you need it.",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        },
        confirmButton = {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (canSkipNext) {
                  Button(
                    onClick = onSkipToday,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Skip next alarm")
                }

                Spacer(modifier = Modifier.height(8.dp))
                }

                OutlinedButton(
                    onClick = onDisableCompletely,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Disable Completely")
                }

                Spacer(modifier = Modifier.height(8.dp))

                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Cancel")
                }
            }
        },
        dismissButton = null
    )
}
