package com.fehmicitiloglu.dailyalarm.ui.screens

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fehmicitiloglu.dailyalarm.BuildConfig
import com.fehmicitiloglu.dailyalarm.R
import com.fehmicitiloglu.dailyalarm.permissions.AlarmReadinessCard
import com.fehmicitiloglu.dailyalarm.ui.components.AlarmSoundPickerDialog
import com.fehmicitiloglu.dailyalarm.ui.components.AlarmSoundSettingRow
import com.fehmicitiloglu.dailyalarm.ui.viewmodel.SettingsViewModel
import com.fehmicitiloglu.dailyalarm.ui.viewmodel.currentAppLocale
import com.fehmicitiloglu.dailyalarm.ui.viewmodel.formatTime
import com.fehmicitiloglu.dailyalarm.util.AppLocaleHelper
import java.time.LocalTime
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activeLocale = currentAppLocale()

    val defaultSnooze by viewModel.defaultSnoozeMinutes.collectAsState()
    val defaultSoundUri by viewModel.defaultSoundUri.collectAsState()
    val use24Hour by viewModel.use24HourFormat.collectAsState()
    val themeMode by viewModel.themeMode.collectAsState()
    val selectedLanguage by viewModel.selectedLanguage.collectAsState()
    val confirmDisable by viewModel.confirmOnDisable.collectAsState()
    var snoozeDraft by remember(defaultSnooze) { mutableFloatStateOf(defaultSnooze.toFloat()) }
    var showDefaultSoundPicker by remember { mutableStateOf(false) }

    if (showDefaultSoundPicker) {
        AlarmSoundPickerDialog(
            currentSoundUri = defaultSoundUri,
            onSoundSelected = { uri ->
                viewModel.setDefaultSoundUri(uri)
                showDefaultSoundPicker = false
            },
            onDismiss = { showDefaultSoundPicker = false }
        )
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.nav_settings),
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.headlineMedium
                    )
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
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            AlarmReadinessCard()
            // Appearance Section
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text(
                        text = stringResource(R.string.settings_appearance),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )

                    // Theme Mode Selector
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(R.string.settings_theme_mode),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )

                        val themeOptions = listOf("SYSTEM", "LIGHT", "DARK")
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            themeOptions.forEachIndexed { index, option ->
                                SegmentedButton(
                                    selected = themeMode == option,
                                    onClick = { viewModel.setThemeMode(option) },
                                    shape = SegmentedButtonDefaults.itemShape(index = index, count = themeOptions.size)
                                ) {
                                    Text(
                                        text = when (option) {
                                            "SYSTEM" -> stringResource(R.string.theme_system)
                                            "LIGHT" -> stringResource(R.string.theme_light)
                                            "DARK" -> stringResource(R.string.theme_dark)
                                            else -> option
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // Language Selector
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(R.string.settings_language),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )

                        val languageOptions = listOf(
                            AppLocaleHelper.LANGUAGE_SYSTEM,
                            AppLocaleHelper.LANGUAGE_EN,
                            AppLocaleHelper.LANGUAGE_TR
                        )
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            languageOptions.forEachIndexed { index, option ->
                                SegmentedButton(
                                    selected = selectedLanguage == option,
                                    onClick = {
                                        if (selectedLanguage != option) {
                                            viewModel.setSelectedLanguage(option)
                                            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                                                (context as? Activity)?.recreate()
                                            }
                                        }
                                    },
                                    shape = SegmentedButtonDefaults.itemShape(index = index, count = languageOptions.size)
                                ) {
                                    Text(
                                        text = when (option) {
                                            AppLocaleHelper.LANGUAGE_SYSTEM -> stringResource(R.string.language_system)
                                            AppLocaleHelper.LANGUAGE_EN -> stringResource(R.string.language_english)
                                            AppLocaleHelper.LANGUAGE_TR -> stringResource(R.string.language_turkish)
                                            else -> option
                                        },
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    // 24-Hour Format Switch
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.settings_24h_time),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            val exampleTime = formatTime(LocalTime.of(14, 30), use24Hour, activeLocale)
                            Text(
                                text = stringResource(R.string.settings_24h_example, exampleTime),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Switch(
                            checked = use24Hour,
                            onCheckedChange = { viewModel.setUse24HourFormat(it) }
                        )
                    }
                }
            }

            // Alarm Defaults Section
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = stringResource(R.string.settings_alarm_defaults),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.settings_default_snooze),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = stringResource(R.string.duration_min_short, snoozeDraft.roundToInt()),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    Slider(
                        value = snoozeDraft,
                        onValueChange = { snoozeDraft = it },
                        onValueChangeFinished = { viewModel.setDefaultSnoozeMinutes(snoozeDraft.roundToInt()) },
                        valueRange = 5f..30f,
                        steps = 4
                    )

                    HorizontalDivider()

                    AlarmSoundSettingRow(
                        label = stringResource(R.string.settings_default_sound),
                        soundUri = defaultSoundUri,
                        onClick = { showDefaultSoundPicker = true }
                    )
                }
            }

            // Defensive UX Safety Section
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = stringResource(R.string.settings_alarm_safety),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.settings_confirm_disable),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = stringResource(R.string.settings_confirm_disable_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Switch(
                            checked = confirmDisable,
                            onCheckedChange = { viewModel.setConfirmOnDisable(it) }
                        )
                    }
                }
            }

            // App Version Info
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = stringResource(R.string.settings_version, BuildConfig.VERSION_NAME),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
