package com.fehmicitiloglu.dailyalarm.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fehmicitiloglu.dailyalarm.domain.model.Alarm
import com.fehmicitiloglu.dailyalarm.domain.repository.AlarmRepository
import com.fehmicitiloglu.dailyalarm.data.repository.SettingsRepository
import com.fehmicitiloglu.dailyalarm.scheduler.AlarmScheduler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.DayOfWeek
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
    val selectedTime: LocalTime = LocalTime.of(7, 30),
    val enabled: Boolean = true,
    val repeatDays: Set<DayOfWeek> = setOf(
        DayOfWeek.MONDAY,
        DayOfWeek.TUESDAY,
        DayOfWeek.WEDNESDAY,
        DayOfWeek.THURSDAY,
        DayOfWeek.FRIDAY
    ),
    val snoozeDurationMinutes: Int = 5,
    val vibrationEnabled: Boolean = true,
    val soundUri: String? = null,
    val use24HourFormat: Boolean = false,
    val isSaving: Boolean = false,
    val errorMessage: String? = null,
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

    private val _uiState = MutableStateFlow(AddEditAlarmUiState(alarmId = alarmId, isLoading = true))
    val uiState: StateFlow<AddEditAlarmUiState> = _uiState.asStateFlow()

    private var originalAlarm: Alarm? = null

    init {
        viewModelScope.launch {
            val defaultSnooze = settingsRepository.defaultSnoozeMinutes.first()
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
                        repeatDays = alarm.repeatDays,
                        snoozeDurationMinutes = alarm.snoozeDurationMinutes,
                        vibrationEnabled = alarm.vibrationEnabled,
                        soundUri = alarm.soundUri,
                        isLoading = false
                    )
                } else {
                    _uiState.value = _uiState.value.copy(
                        snoozeDurationMinutes = defaultSnooze,
                        isDeleted = true,
                        isLoading = false
                    )
                }
            } else {
                _uiState.value = _uiState.value.copy(
                    snoozeDurationMinutes = defaultSnooze,
                    isLoading = false
                )
            }
        }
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
        _uiState.value = _uiState.value.copy(soundUri = soundUri)
    }

    fun saveAlarm() {
        if (_uiState.value.isSaving || _uiState.value.isSaved) return
        val currentState = _uiState.value
        _uiState.value = currentState.copy(isSaving = true, errorMessage = null)
        viewModelScope.launch {
            try {
            val alarm = Alarm(
                id = currentState.alarmId ?: 0L,
                title = currentState.title.trim(),
                time = currentState.selectedTime,
                enabled = currentState.enabled,
                repeatDays = currentState.repeatDays,
                soundUri = currentState.soundUri,
                vibrationEnabled = currentState.vibrationEnabled,
                snoozeDurationMinutes = currentState.snoozeDurationMinutes,
                oneShotDate = originalAlarm?.oneShotDate,
                createdAt = originalAlarm?.createdAt ?: System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis()
            )

            val savedId = if (currentState.alarmId == null || currentState.alarmId == 0L) {
                repository.insertAlarm(alarm)
            } else {
                repository.updateAlarm(alarm)
                currentState.alarmId
            }

            originalAlarm = alarm.copy(id = savedId)
            _uiState.value = _uiState.value.copy(alarmId = savedId)
            try {
                alarmScheduler.scheduleAlarm(savedId)
            } catch (_: IllegalStateException) {
                // The alarm is persisted. The list explains how to grant exact alarm access.
            } catch (_: SecurityException) {
                // Permission readiness is shown on the alarm list after saving.
            }
            _uiState.value = _uiState.value.copy(isSaved = true, isSaving = false)
            } catch (error: Exception) {
                if (error is kotlinx.coroutines.CancellationException) throw error
                _uiState.value = _uiState.value.copy(
                    isSaving = false,
                    errorMessage = "Could not save this alarm. Please try again."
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
                if (error is kotlinx.coroutines.CancellationException) throw error
                _uiState.value = _uiState.value.copy(errorMessage = "Could not delete this alarm. Please try again.")
            }
        }
    }
}
