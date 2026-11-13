package com.fehmicitiloglu.dailyalarm.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fehmicitiloglu.dailyalarm.R
import com.fehmicitiloglu.dailyalarm.data.repository.AlarmValidationException
import com.fehmicitiloglu.dailyalarm.data.repository.SettingsRepository
import com.fehmicitiloglu.dailyalarm.domain.calculator.IntervalAlarmCalculator
import com.fehmicitiloglu.dailyalarm.domain.model.Alarm
import com.fehmicitiloglu.dailyalarm.domain.model.QuietHours
import com.fehmicitiloglu.dailyalarm.domain.repository.AlarmRepository
import com.fehmicitiloglu.dailyalarm.scheduler.AlarmScheduler
import com.fehmicitiloglu.dailyalarm.util.AlarmSoundHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalTime

enum class RepeatPreset {
    EVERY_DAY,
    WEEKDAYS,
    WEEKENDS,
    NONE,
    CUSTOM
}

data class AddEditAlarmUiState(
    val alarmId: Long? = null,
    val title: String = "",
    val selectedTime: LocalTime = LocalTime.now().plusHours(1).withSecond(0).withNano(0),
    val enabled: Boolean = true,
    val repeatDays: Set<DayOfWeek> = emptySet(),
    val intervalMode: Boolean = false,
    val intervalHours: String = "5",
    val intervalMinutes: String = "0",
    val quietHoursEnabled: Boolean = true,
    val quietHours: List<QuietHours> = listOf(QuietHours(LocalTime.of(23, 0), LocalTime.of(8, 0))),
    val intervalAnchorMillis: Long? = null,
    val snoozeDurationMinutes: Int = 5,
    val vibrationEnabled: Boolean = true,
    val soundUri: String? = null,
    val use24HourFormat: Boolean = false,
    val isSaving: Boolean = false,
    val errorMessage: UiText? = null,
    val isSaved: Boolean = false,
    val isDeleted: Boolean = false,
    val isLoading: Boolean = false
)

class AddEditAlarmViewModel(
    private val alarmId: Long?,
    private val repository: AlarmRepository,
    private val settingsRepository: SettingsRepository,
    private val alarmScheduler: AlarmScheduler
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        AddEditAlarmUiState(
            alarmId = alarmId,
            use24HourFormat = settingsRepository.isDevice24HourFormat(),
            isLoading = true
        )
    )
    val uiState: StateFlow<AddEditAlarmUiState> = _uiState.asStateFlow()

    private var originalAlarm: Alarm? = null

    init {
        viewModelScope.launch {
            val defaultSnooze = settingsRepository.defaultSnoozeMinutes.first()
            val defaultSound = settingsRepository.defaultSoundUri.first()
            val use24Hour = settingsRepository.use24HourFormat.first()
            _uiState.value = _uiState.value.copy(use24HourFormat = use24Hour)
            if (alarmId != null) {
                val alarm = repository.getAlarmById(alarmId)
                if (alarm != null) {
                    originalAlarm = alarm
                    _uiState.value = _uiState.value.copy(
                        alarmId = alarm.id,
                        title = alarm.title,
                        selectedTime = alarm.time,
                        enabled = alarm.enabled,
                        intervalMode = alarm.isInterval,
                        intervalHours = ((alarm.intervalMinutes ?: 300) / 60).toString(),
                        intervalMinutes = ((alarm.intervalMinutes ?: 300) % 60).toString(),
                        intervalAnchorMillis = alarm.intervalAnchorMillis,
                        quietHoursEnabled = if (alarm.isInterval) alarm.quietHours.isNotEmpty() else true,
                        quietHours = alarm.quietHours.ifEmpty { listOf(QuietHours(LocalTime.of(23, 0), LocalTime.of(8, 0))) },
                        repeatDays = alarm.repeatDays,
                        snoozeDurationMinutes = alarm.snoozeDurationMinutes,
                        vibrationEnabled = alarm.vibrationEnabled,
                        soundUri = AlarmSoundHelper.normalizeSoundUri(alarm.soundUri),
                        isLoading = false
                    )
                } else {
                    _uiState.value = _uiState.value.copy(
                        snoozeDurationMinutes = defaultSnooze,
                        soundUri = defaultSound,
                        isDeleted = true,
                        isLoading = false
                    )
                }
            } else {
                _uiState.value = _uiState.value.copy(
                    snoozeDurationMinutes = defaultSnooze,
                    soundUri = defaultSound,
                    isLoading = false
                )
            }
        }
        viewModelScope.launch {
            settingsRepository.use24HourFormat.collect { use24Hour ->
                if (!_uiState.value.isLoading && _uiState.value.use24HourFormat != use24Hour) {
                    _uiState.value = _uiState.value.copy(use24HourFormat = use24Hour)
                }
            }
        }
    }

    fun onIntervalModeChange(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(intervalMode = enabled, errorMessage = null)
    }

    fun onIntervalDurationChange(hours: String, minutes: String) {
        _uiState.value = _uiState.value.copy(
            intervalHours = hours,
            intervalMinutes = minutes,
            errorMessage = null,
            intervalAnchorMillis = if (originalAlarm?.intervalMinutes == (hours.toIntOrNull() ?: 0) * 60 + (minutes.toIntOrNull() ?: 0)) {
                originalAlarm?.intervalAnchorMillis
            } else null
        )
    }

    fun onQuietHoursEnabled(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(quietHoursEnabled = enabled, errorMessage = null)
    }

    fun onQuietHoursChange(windows: List<QuietHours>) {
        _uiState.value = _uiState.value.copy(quietHours = windows, errorMessage = null)
    }

    fun onTitleChange(title: String) {
        _uiState.value = _uiState.value.copy(title = title)
    }

    fun onTimeChange(time: LocalTime) {
        _uiState.value = _uiState.value.copy(selectedTime = time)
    }

    fun onRepeatDayToggle(day: DayOfWeek) {
        val currentDays = _uiState.value.repeatDays.toMutableSet()
        if (currentDays.contains(day)) {
            currentDays.remove(day)
        } else {
            currentDays.add(day)
        }
        _uiState.value = _uiState.value.copy(repeatDays = currentDays)
    }

    fun onRepeatPresetSelected(preset: RepeatPreset) {
        val days = when (preset) {
            RepeatPreset.EVERY_DAY -> DayOfWeek.entries.toSet()
            RepeatPreset.WEEKDAYS -> setOf(
                DayOfWeek.MONDAY,
                DayOfWeek.TUESDAY,
                DayOfWeek.WEDNESDAY,
                DayOfWeek.THURSDAY,
                DayOfWeek.FRIDAY
            )
            RepeatPreset.WEEKENDS -> setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)
            RepeatPreset.NONE -> emptySet()
            RepeatPreset.CUSTOM -> _uiState.value.repeatDays
        }
        _uiState.value = _uiState.value.copy(repeatDays = days)
    }

    fun onSnoozeDurationChange(minutes: Int) {
        _uiState.value = _uiState.value.copy(snoozeDurationMinutes = minutes.coerceIn(5, 30))
    }

    fun onVibrationToggle(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(vibrationEnabled = enabled)
    }

    fun onSoundUriChange(soundUri: String?) {
        _uiState.value = _uiState.value.copy(soundUri = AlarmSoundHelper.normalizeSoundUri(soundUri))
    }

    fun saveAlarm() {
        if (_uiState.value.isSaving || _uiState.value.isSaved) return
        val currentState = _uiState.value
        val interval = if (currentState.intervalMode) {
            val hours = currentState.intervalHours.toIntOrNull()
            val minutes = currentState.intervalMinutes.toIntOrNull()
            if (hours == null || hours !in 0..168 || minutes == null || minutes !in 0..59 || hours * 60 + minutes !in 1..10080) {
                _uiState.value = currentState.copy(errorMessage = UiText.Resource(R.string.error_interval_range))
                return
            }
            hours * 60 + minutes
        } else null
        _uiState.value = currentState.copy(isSaving = true, errorMessage = null)
        viewModelScope.launch {
            try {
                val alarm = Alarm(
                    id = currentState.alarmId ?: 0L,
                    title = currentState.title.trim(),
                    time = currentState.selectedTime,
                    enabled = currentState.enabled,
                    repeatDays = currentState.repeatDays,
                    soundUri = AlarmSoundHelper.normalizeSoundUri(currentState.soundUri),
                    vibrationEnabled = currentState.vibrationEnabled,
                    snoozeDurationMinutes = currentState.snoozeDurationMinutes,
                    oneShotDate = originalAlarm?.oneShotDate,
                    intervalMinutes = interval,
                    intervalAnchorMillis = if (interval != null && originalAlarm?.intervalMinutes == interval) {
                        originalAlarm?.intervalAnchorMillis
                    } else null,
                    quietHours = if (interval != null && currentState.quietHoursEnabled) currentState.quietHours else emptyList(),
                    createdAt = originalAlarm?.createdAt ?: System.currentTimeMillis(),
                    updatedAt = System.currentTimeMillis()
                )

                // Validate reachability with enabled = true so editing a disabled interval alarm still saves.
                if (alarm.isInterval && IntervalAlarmCalculator.nextInstant(
                        alarm.copy(
                            enabled = true,
                            intervalAnchorMillis = alarm.intervalAnchorMillis ?: System.currentTimeMillis()
                        ),
                        Instant.now()
                    ) == null
                ) {
                    _uiState.value = _uiState.value.copy(
                        isSaving = false,
                        errorMessage = UiText.Resource(R.string.error_no_rings_outside_quiet)
                    )
                    return@launch
                }
                val savedId = if (currentState.alarmId == null || currentState.alarmId == 0L) {
                    repository.insertAlarm(alarm)
                } else {
                    repository.updateAlarm(alarm)
                    currentState.alarmId
                }

                originalAlarm = repository.getAlarmById(savedId) ?: alarm.copy(id = savedId)
                _uiState.value = _uiState.value.copy(alarmId = savedId)
                try {
                    alarmScheduler.cancelAlarm(savedId)
                    alarmScheduler.scheduleAlarm(savedId)
                } catch (_: IllegalStateException) {
                    // The alarm is persisted. The list explains how to grant exact alarm access.
                } catch (_: SecurityException) {
                    // Permission readiness is shown on the alarm list after saving.
                }
                _uiState.value = _uiState.value.copy(isSaved = true, isSaving = false)
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                val errorText = when (error) {
                    is AlarmValidationException -> UiText.Resource(error.messageResId)
                    is IllegalArgumentException -> error.message?.let { UiText.Plain(it) }
                        ?: UiText.Resource(R.string.error_save_alarm)
                    else -> UiText.Resource(R.string.error_save_alarm)
                }
                _uiState.value = _uiState.value.copy(
                    isSaving = false,
                    errorMessage = errorText
                )
            }
        }
    }

    fun deleteAlarm() {
        viewModelScope.launch {
            try {
                val id = _uiState.value.alarmId
                if (id != null && id != 0L) {
                    alarmScheduler.cancelAlarm(id)
                    repository.deleteAlarm(id)
                }
                _uiState.value = _uiState.value.copy(isDeleted = true)
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                _uiState.value = _uiState.value.copy(errorMessage = UiText.Resource(R.string.error_delete_alarm))
            }
        }
    }
}
