package com.fehmicitiloglu.dailyalarm.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fehmicitiloglu.dailyalarm.R
import com.fehmicitiloglu.dailyalarm.ui.theme.OnSkippedOrangeContainer
import com.fehmicitiloglu.dailyalarm.ui.theme.SkippedOrangeContainer
import com.fehmicitiloglu.dailyalarm.ui.viewmodel.AlarmBadgeStatus
import com.fehmicitiloglu.dailyalarm.ui.viewmodel.AlarmItemUiState
import com.fehmicitiloglu.dailyalarm.ui.viewmodel.asString
import com.fehmicitiloglu.dailyalarm.util.AlarmSoundHelper
import java.time.LocalDate

@Composable
fun AlarmCard(
    itemState: AlarmItemUiState,
    onToggle: (Boolean) -> Unit,
    onSkipToday: () -> Unit,
    onRestore: () -> Unit,
    onPause: () -> Unit,
    onClearPause: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showMenu by remember { mutableStateOf(false) }
    val alarm = itemState.alarmWithDetails.alarm

    val cardAlpha = if (alarm.enabled) 1.0f else 0.6f
    val timeText = itemState.formattedTime.asString()
    val repeatText = itemState.formattedRepeat.asString()
    val nextText = itemState.formattedNextOccurrence.asString()
    val defaultAlarmTitle = stringResource(R.string.default_alarm_title)
    val toggleDescription = stringResource(
        R.string.cd_alarm_toggle,
        alarm.title.ifBlank { defaultAlarmTitle },
        timeText
    )

    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onEdit() },
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier
                .padding(16.dp)
                .fillMaxWidth()
        ) {
            // Header Row: Badge & Switch
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusBadge(
                    badgeStatus = itemState.badgeStatus,
                    pauseUntilDateStr = itemState.pauseUntilDate?.toString()
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(
                        checked = alarm.enabled,
                        onCheckedChange = onToggle,
                        modifier = Modifier.semantics {
                            contentDescription = toggleDescription
                        }
                    )

                    IconButton(onClick = { showMenu = true }) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = stringResource(R.string.cd_alarm_options)
                        )
                    }

                    DropdownMenu(
                        expanded = showMenu,
                        onDismissRequest = { showMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_edit)) },
                            leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
                            onClick = {
                                showMenu = false
                                onEdit()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_pause_vacation)) },
                            leadingIcon = { Icon(Icons.Outlined.DateRange, contentDescription = null) },
                            onClick = {
                                showMenu = false
                                onPause()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_delete)) },
                            leadingIcon = { Icon(Icons.Outlined.Delete, contentDescription = null) },
                            onClick = {
                                showMenu = false
                                onDelete()
                            }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Time Display
            Text(
                text = timeText,
                fontSize = 44.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = cardAlpha)
            )

            if (alarm.isInterval && itemState.formattedQuietHours.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                val quietRanges = itemState.formattedQuietHours
                    .map { (start, end) -> "${start.asString()}–${end.asString()}" }
                    .joinToString(" · ")
                Text(
                    text = stringResource(R.string.label_quiet_hours_summary, quietRanges),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Name & Repeat Rule
            val titleText = if (alarm.title.isNotBlank()) "${alarm.title} • " else ""
            Text(
                text = "$titleText$repeatText",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = cardAlpha)
            )

            if (AlarmSoundHelper.isSilentSound(alarm.soundUri)) {
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.NotificationsOff,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = cardAlpha),
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = stringResource(R.string.badge_silent),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = cardAlpha)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Calculated Next Occurrence String
            Text(
                text = nextText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary.copy(alpha = cardAlpha),
                fontWeight = FontWeight.SemiBold
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Quick Action Bar
            if (alarm.enabled) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    when (itemState.badgeStatus) {
                        AlarmBadgeStatus.SKIPPED_TODAY -> {
                            OutlinedButton(
                                onClick = onRestore,
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Outlined.Restore, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.action_restore_today))
                            }
                        }
                        AlarmBadgeStatus.PAUSED -> {
                            OutlinedButton(
                                onClick = onClearPause,
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Outlined.Restore, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.action_resume_alarm))
                            }
                        }
                        AlarmBadgeStatus.ACTIVE -> {
                            if (!alarm.isOneShot) {
                                OutlinedButton(
                                    onClick = onSkipToday,
                                    enabled = itemState.nextOccurrence?.toLocalDate() == LocalDate.now(),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Outlined.SkipNext, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.action_skip_today))
                                }
                            }
                        }
                        AlarmBadgeStatus.DISABLED -> {}
                    }
                }
            }
        }
    }
}

@Composable
fun StatusBadge(
    badgeStatus: AlarmBadgeStatus,
    pauseUntilDateStr: String?,
    modifier: Modifier = Modifier
) {
    val (containerColor, textColor, label) = when (badgeStatus) {
        AlarmBadgeStatus.ACTIVE -> Triple(
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer,
            stringResource(R.string.status_active)
        )
        AlarmBadgeStatus.SKIPPED_TODAY -> Triple(
            SkippedOrangeContainer,
            OnSkippedOrangeContainer,
            stringResource(R.string.status_skipped_today)
        )
        AlarmBadgeStatus.PAUSED -> Triple(
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.onTertiaryContainer,
            stringResource(R.string.status_paused)
        )
        AlarmBadgeStatus.DISABLED -> Triple(
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant,
            stringResource(R.string.status_off)
        )
    }

    Surface(
        modifier = modifier,
        color = containerColor,
        shape = RoundedCornerShape(8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = textColor,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}
