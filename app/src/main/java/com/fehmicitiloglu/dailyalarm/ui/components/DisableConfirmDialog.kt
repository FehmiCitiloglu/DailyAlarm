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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fehmicitiloglu.dailyalarm.R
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
                text = stringResource(R.string.disable_dialog_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column {
                val message = when {
                    canSkipNext && alarm.title.isNotBlank() ->
                        stringResource(R.string.disable_dialog_message_skip_named, alarm.title)
                    canSkipNext ->
                        stringResource(R.string.disable_dialog_message_skip_unnamed)
                    alarm.title.isNotBlank() ->
                        stringResource(R.string.disable_dialog_message_off_named, alarm.title)
                    else ->
                        stringResource(R.string.disable_dialog_message_off_unnamed)
                }
                Text(
                    text = message,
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
                        Text(stringResource(R.string.action_skip_today))
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                }

                OutlinedButton(
                    onClick = onDisableCompletely,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(stringResource(R.string.action_disable_completely))
                }

                Spacer(modifier = Modifier.height(8.dp))

                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        },
        dismissButton = null
    )
}
