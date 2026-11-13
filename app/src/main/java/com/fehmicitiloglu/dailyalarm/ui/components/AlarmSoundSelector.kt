package com.fehmicitiloglu.dailyalarm.ui.components

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fehmicitiloglu.dailyalarm.R
import com.fehmicitiloglu.dailyalarm.util.AlarmSoundHelper
import com.fehmicitiloglu.dailyalarm.util.AlarmSoundOption
import com.fehmicitiloglu.dailyalarm.util.AlarmSoundPreviewPlayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val DEFAULT_PREVIEW_KEY = "__default_alarm_sound__"

@Composable
fun rememberResolvedSoundLabel(soundUri: String?): String {
    val context = LocalContext.current
    val normalized = AlarmSoundHelper.normalizeSoundUri(soundUri)
    val resolvedTitle by produceState<String?>(
        initialValue = null,
        key1 = normalized,
        key2 = context
    ) {
        value = withContext(Dispatchers.IO) {
            when (normalized) {
                null -> AlarmSoundHelper.getDefaultAlarmTitle(context)
                AlarmSoundHelper.SILENT_SOUND_URI -> null
                else -> AlarmSoundHelper.resolveSoundTitle(context, normalized)
            }
        }
    }

    return when (normalized) {
        null -> if (resolvedTitle != null) {
            stringResource(R.string.sound_system_default_named, resolvedTitle!!)
        } else {
            stringResource(R.string.sound_system_default)
        }
        AlarmSoundHelper.SILENT_SOUND_URI -> stringResource(R.string.sound_silent)
        else -> resolvedTitle ?: stringResource(R.string.sound_custom)
    }
}

@Composable
fun AlarmSoundSettingRow(
    label: String,
    soundUri: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val soundLabel = rememberResolvedSoundLabel(soundUri)
    val isSilent = AlarmSoundHelper.isSilentSound(soundUri)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (isSilent) Icons.Outlined.NotificationsOff else Icons.Outlined.MusicNote,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = soundLabel,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun AlarmSoundPickerDialog(
    currentSoundUri: String?,
    onSoundSelected: (String?) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var selectedUri by remember(currentSoundUri) {
        mutableStateOf(AlarmSoundHelper.normalizeSoundUri(currentSoundUri))
    }
    var previewingKey by remember { mutableStateOf<String?>(null) }
    var previewError by remember { mutableStateOf(false) }

    val previewPlayer = remember(context) { AlarmSoundPreviewPlayer(context) }
    DisposableEffect(previewPlayer) {
        onDispose { previewPlayer.stop() }
    }

    val tonesResult by produceState<Pair<String?, List<AlarmSoundOption>>?>(
        initialValue = null,
        key1 = context
    ) {
        value = withContext(Dispatchers.IO) {
            AlarmSoundHelper.getDefaultAlarmTitle(context) to
                AlarmSoundHelper.loadDeviceAlarmTones(context)
        }
    }

    val defaultToneTitle = tonesResult?.first
    val deviceTones = tonesResult?.second.orEmpty()
    val hasCustomExternalSelection = selectedUri != null &&
        !AlarmSoundHelper.isSilentSound(selectedUri) &&
        deviceTones.none { it.uri == selectedUri }

    fun startOrTogglePreview(targetUri: String?, previewKey: String, selectTarget: Boolean = false) {
        if (selectTarget) {
            selectedUri = targetUri
        }
        previewError = false
        if (previewingKey == previewKey) {
            previewPlayer.stop()
            previewingKey = null
        } else {
            previewingKey = previewKey
            previewPlayer.play(
                soundUri = targetUri,
                onEnded = { previewingKey = null },
                onError = {
                    previewingKey = null
                    previewError = true
                }
            )
        }
    }

    val openAudioLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            val uriString = uri.toString()
            selectedUri = uriString
            previewError = false
            previewingKey = uriString
            previewPlayer.play(
                soundUri = uriString,
                onEnded = { previewingKey = null },
                onError = {
                    previewingKey = null
                    previewError = true
                }
            )
        }
    }

    val systemDefaultLabel = if (defaultToneTitle != null) {
        stringResource(R.string.sound_system_default_named, defaultToneTitle)
    } else {
        stringResource(R.string.sound_system_default)
    }
    val silentLabel = stringResource(R.string.sound_silent)

    AlertDialog(
        onDismissRequest = {
            previewPlayer.stop()
            onDismiss()
        },
        title = { Text(stringResource(R.string.dialog_choose_sound_title)) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                ) {
                    item(key = "system_default") {
                        SoundOptionRow(
                            title = systemDefaultLabel,
                            selected = selectedUri == null,
                            isPreviewing = previewingKey == DEFAULT_PREVIEW_KEY,
                            showPreviewButton = true,
                            onSelect = {
                                startOrTogglePreview(
                                    targetUri = null,
                                    previewKey = DEFAULT_PREVIEW_KEY,
                                    selectTarget = true
                                )
                            },
                            onTogglePreview = {
                                startOrTogglePreview(
                                    targetUri = null,
                                    previewKey = DEFAULT_PREVIEW_KEY,
                                    selectTarget = true
                                )
                            }
                        )
                    }

                    item(key = "silent") {
                        SoundOptionRow(
                            title = silentLabel,
                            selected = AlarmSoundHelper.isSilentSound(selectedUri),
                            isPreviewing = false,
                            showPreviewButton = false,
                            onSelect = {
                                previewPlayer.stop()
                                previewingKey = null
                                previewError = false
                                selectedUri = AlarmSoundHelper.SILENT_SOUND_URI
                            },
                            onTogglePreview = {}
                        )
                    }

                    if (hasCustomExternalSelection && selectedUri != null) {
                        val customKey = selectedUri!!
                        item(key = "custom_selected") {
                            val customLabel = rememberResolvedSoundLabel(customKey)
                            SoundOptionRow(
                                title = customLabel,
                                selected = true,
                                isPreviewing = previewingKey == customKey,
                                showPreviewButton = true,
                                onSelect = {
                                    startOrTogglePreview(
                                        targetUri = customKey,
                                        previewKey = customKey,
                                        selectTarget = true
                                    )
                                },
                                onTogglePreview = {
                                    startOrTogglePreview(
                                        targetUri = customKey,
                                        previewKey = customKey,
                                        selectTarget = true
                                    )
                                }
                            )
                        }
                    }

                    item(key = "device_tones_header") {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                        Text(
                            text = stringResource(R.string.sound_device_tones_header),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                        )
                    }

                    if (tonesResult == null) {
                        item(key = "tones_loading") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 12.dp),
                                horizontalArrangement = Arrangement.Center
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(24.dp))
                            }
                        }
                    } else if (deviceTones.isEmpty()) {
                        item(key = "tones_empty") {
                            Text(
                                text = stringResource(R.string.sound_no_device_tones),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp)
                            )
                        }
                    } else {
                        items(
                            items = deviceTones,
                            key = { it.uri ?: it.title }
                        ) { option ->
                            val optionUri = option.uri
                            if (optionUri != null) {
                                SoundOptionRow(
                                    title = option.title,
                                    selected = selectedUri == optionUri,
                                    isPreviewing = previewingKey == optionUri,
                                    showPreviewButton = true,
                                    onSelect = {
                                        startOrTogglePreview(
                                            targetUri = optionUri,
                                            previewKey = optionUri,
                                            selectTarget = true
                                        )
                                    },
                                    onTogglePreview = {
                                        startOrTogglePreview(
                                            targetUri = optionUri,
                                            previewKey = optionUri,
                                            selectTarget = true
                                        )
                                    }
                                )
                            }
                        }
                    }
                }

                if (previewError) {
                    Text(
                        text = stringResource(R.string.sound_error_unplayable),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                OutlinedButton(
                    onClick = { openAudioLauncher.launch(arrayOf("audio/*")) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.FolderOpen,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.action_choose_audio_file))
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    previewPlayer.stop()
                    onSoundSelected(selectedUri)
                }
            ) {
                Text(stringResource(R.string.action_done))
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    previewPlayer.stop()
                    onDismiss()
                }
            ) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@Composable
private fun SoundOptionRow(
    title: String,
    selected: Boolean,
    isPreviewing: Boolean,
    showPreviewButton: Boolean,
    onSelect: () -> Unit,
    onTogglePreview: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onSelect)
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(
            selected = selected,
            onClick = onSelect
        )
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(end = 4.dp)
        )
        if (showPreviewButton) {
            IconButton(onClick = onTogglePreview) {
                Icon(
                    imageVector = if (isPreviewing) Icons.Outlined.Stop else Icons.Outlined.PlayArrow,
                    contentDescription = if (isPreviewing) {
                        stringResource(R.string.cd_stop_preview)
                    } else {
                        stringResource(R.string.cd_preview_sound, title)
                    },
                    tint = if (isPreviewing) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
        }
    }
}
