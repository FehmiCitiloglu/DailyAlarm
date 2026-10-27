package com.fehmicitiloglu.dailyalarm.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fehmicitiloglu.dailyalarm.data.repository.SettingsRepository
import com.fehmicitiloglu.dailyalarm.domain.calculator.NextAlarmCalculator
import com.fehmicitiloglu.dailyalarm.domain.model.AlarmWithDetails
import com.fehmicitiloglu.dailyalarm.domain.model.ExceptionType
import com.fehmicitiloglu.dailyalarm.domain.repository.AlarmRepository
import com.fehmicitiloglu.dailyalarm.scheduler.AlarmScheduler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

enum class TimelineOccurrenceStatus {
    NORMAL,
    SKIPPED,
    PAUSED,
    DISABLED
}

data class TimelineItemUiState(
    val alarmId: Long,
    val alarmTitle: String,
    val time: LocalTime,
    val date: LocalDate,
    val formattedTime: String,
    val status: TimelineOccurrenceStatus,
    val repeatSummary: String
)

data class DayGroupTimelineUiState(
    val date: LocalDate,
    val formattedDayHeader: String,
    val items: List<TimelineItemUiState>
)

data class UpcomingTimelineUiState(
    val dayGroups: List<DayGroupTimelineUiState> = emptyList(),
    val use24HourFormat: Boolean = false,
    val isLoading: Boolean = false,
    val errorMessage: String? = null
)

class UpcomingTimelineViewModel(
    private val repository: AlarmRepository,
    private val settingsRepository: SettingsRepository,
    private val alarmScheduler: AlarmScheduler
) : ViewModel() {

    private val _uiState = MutableStateFlow(UpcomingTimelineUiState(isLoading = true))
    val uiState: StateFlow<UpcomingTimelineUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                repository.getAlarmsWithDetails(),
                settingsRepository.use24HourFormat,
                alarmClockTicks()
            ) { alarmsWithDetails, use24Hour, now ->
                val dayGroups = AlarmTimelineBuilder.buildTimeline(alarmsWithDetails, use24Hour, now)
                UpcomingTimelineUiState(
                    dayGroups = dayGroups,
                    use24HourFormat = use24Hour,
                    isLoading = false
                )
            }.collect { updatedState ->
                _uiState.value = updatedState.copy(errorMessage = _uiState.value.errorMessage)
            }
        }
    }

    fun skipOccurrence(alarmId: Long, date: LocalDate) {
        launchAlarmAction {
            repository.skipOccurrence(alarmId, date)
            alarmScheduler.scheduleAlarm(alarmId)
        }
    }

    fun restoreOccurrence(alarmId: Long, date: LocalDate) {
        launchAlarmAction {
            repository.undoSkip(alarmId, date)
            alarmScheduler.scheduleAlarm(alarmId)
        }
    }

    fun clearError() {
        _uiState.value = _uiState.value.copy(errorMessage = null)
    }

    private fun launchAlarmAction(action: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                action()
            } catch (error: Exception) {
                if (error is kotlinx.coroutines.CancellationException) throw error
                _uiState.value = _uiState.value.copy(
                    errorMessage = "Could not update this occurrence. Check alarm permissions and try again."
                )
            }
        }
    }


}
