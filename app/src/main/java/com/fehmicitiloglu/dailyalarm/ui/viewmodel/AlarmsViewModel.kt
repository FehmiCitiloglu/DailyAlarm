package com.fehmicitiloglu.dailyalarm.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fehmicitiloglu.dailyalarm.R
import com.fehmicitiloglu.dailyalarm.data.repository.SettingsRepository
import com.fehmicitiloglu.dailyalarm.domain.calculator.NextAlarmCalculator
import com.fehmicitiloglu.dailyalarm.domain.model.Alarm
import com.fehmicitiloglu.dailyalarm.domain.model.AlarmWithDetails
import com.fehmicitiloglu.dailyalarm.domain.model.ExceptionType
import com.fehmicitiloglu.dailyalarm.domain.repository.AlarmRepository
import com.fehmicitiloglu.dailyalarm.scheduler.AlarmScheduler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime

enum class AlarmBadgeStatus {
    ACTIVE,
    SKIPPED_TODAY,
    PAUSED,
    DISABLED
}

data class AlarmItemUiState(
    val alarmWithDetails: AlarmWithDetails,
    val nextOccurrence: LocalDateTime?,
    val formattedTime: UiText,
    val formattedRepeat: UiText,
    val formattedNextOccurrence: UiText,
    val formattedQuietHours: List<Pair<UiText, UiText>> = emptyList(),
    val badgeStatus: AlarmBadgeStatus,
    val pauseUntilDate: LocalDate? = null,
    val todaySkippedDate: LocalDate? = null
)

data class AlarmsUiState(
    val alarmItems: List<AlarmItemUiState> = emptyList(),
    val use24HourFormat: Boolean = false,
    val confirmOnDisable: Boolean = true,
    val alarmToDisablePrompt: Alarm? = null,
    val alarmToPausePrompt: Alarm? = null,
    val isLoading: Boolean = false,
    val errorMessage: UiText? = null
)

sealed interface UndoEvent {
    data class AlarmSkipped(
        val alarmId: Long,
        val alarmTitle: String?,
        val skippedDate: LocalDate,
        val message: UiText
    ) : UndoEvent
}

class AlarmsViewModel(
    private val repository: AlarmRepository,
    private val settingsRepository: SettingsRepository,
    private val alarmScheduler: AlarmScheduler
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        AlarmsUiState(
            use24HourFormat = settingsRepository.isDevice24HourFormat(),
            isLoading = true
        )
    )
    val uiState: StateFlow<AlarmsUiState> = _uiState.asStateFlow()

    private val _undoEvents = MutableSharedFlow<UndoEvent>()
    val undoEvents: SharedFlow<UndoEvent> = _undoEvents.asSharedFlow()

    init {
        viewModelScope.launch {
            combine(
                repository.getAlarmsWithDetails(),
                settingsRepository.use24HourFormat,
                settingsRepository.confirmOnDisable,
                alarmClockTicks()
            ) { alarmsWithDetails, use24Hour, confirmDisable, now ->
                val today = now.toLocalDate()

                val items = alarmsWithDetails.map { details ->
                    mapToItemUiState(details, now, today, use24Hour)
                }.sortedWith(compareBy<AlarmItemUiState> { !it.alarmWithDetails.alarm.enabled }
                    .thenBy { it.nextOccurrence ?: LocalDateTime.MAX }
                    .thenBy { it.alarmWithDetails.alarm.time })

                _uiState.value.copy(
                    alarmItems = items,
                    use24HourFormat = use24Hour,
                    confirmOnDisable = confirmDisable,
                    isLoading = false
                )
            }.collect { updatedState ->
                _uiState.value = _uiState.value.copy(
                    alarmItems = updatedState.alarmItems,
                    use24HourFormat = updatedState.use24HourFormat,
                    confirmOnDisable = updatedState.confirmOnDisable,
                    isLoading = false
                )
            }
        }
    }

    private fun mapToItemUiState(
        details: AlarmWithDetails,
        now: LocalDateTime,
        today: LocalDate,
        use24Hour: Boolean
    ): AlarmItemUiState {
        val alarm = details.alarm
        val formattedTime = if (alarm.isInterval) {
            formatIntervalUiText(alarm.intervalMinutes!!)
        } else {
            UiText.FormattedTime(alarm.time, use24Hour)
        }
        val formattedRepeat = if (alarm.isInterval) {
            UiText.Resource(R.string.mode_repeating_interval)
        } else {
            formatRepeatDaysUiText(alarm.repeatDays)
        }
        val formattedQuietHours = if (alarm.isInterval) {
            alarm.quietHours.map {
                UiText.FormattedTime(it.start, use24Hour) to UiText.FormattedTime(it.end, use24Hour)
            }
        } else {
            emptyList()
        }

        if (!alarm.enabled) {
            return AlarmItemUiState(
                alarmWithDetails = details,
                nextOccurrence = null,
                formattedTime = formattedTime,
                formattedRepeat = formattedRepeat,
                formattedNextOccurrence = UiText.Resource(R.string.alarm_disabled),
                formattedQuietHours = formattedQuietHours,
                badgeStatus = AlarmBadgeStatus.DISABLED
            )
        }

        val todayException = details.exceptions.firstOrNull { it.date == today && it.type == ExceptionType.SKIPPED }
        val activePause = details.pauses.filter { pause ->
            !today.isBefore(pause.startDate) && !today.isAfter(pause.endDate)
        }.maxByOrNull { it.endDate }

        val nextOccurrence = NextAlarmCalculator.getNextOccurrence(
            alarm = alarm,
            fromDateTime = now,
            exceptions = details.exceptions,
            pauses = details.pauses
        )

        val badgeStatus: AlarmBadgeStatus
        val formattedNext: UiText
        var pauseUntilDate: LocalDate? = null
        var todaySkippedDate: LocalDate? = null

        when {
            todayException != null && activePause == null -> {
                badgeStatus = AlarmBadgeStatus.SKIPPED_TODAY
                todaySkippedDate = today
                formattedNext = if (nextOccurrence != null) {
                    UiText.Resource(
                        R.string.alarm_today_skipped_next,
                        UiText.FormattedDateTime(nextOccurrence, use24Hour)
                    )
                } else {
                    UiText.Resource(R.string.alarm_today_skipped)
                }
            }
            activePause != null -> {
                badgeStatus = AlarmBadgeStatus.PAUSED
                pauseUntilDate = activePause.endDate
                val formattedEndDate = UiText.FormattedDate(activePause.endDate, R.string.date_pattern_short)
                formattedNext = if (nextOccurrence != null) {
                    UiText.Resource(
                        R.string.alarm_paused_until_next,
                        formattedEndDate,
                        UiText.FormattedDateTime(nextOccurrence, use24Hour)
                    )
                } else {
                    UiText.Resource(R.string.alarm_paused_until, formattedEndDate)
                }
            }
            else -> {
                badgeStatus = AlarmBadgeStatus.ACTIVE
                formattedNext = if (nextOccurrence != null) {
                    UiText.Resource(
                        R.string.alarm_next_prefix,
                        UiText.FormattedDateTime(nextOccurrence, use24Hour)
                    )
                } else {
                    UiText.Resource(R.string.alarm_no_upcoming)
                }
            }
        }

        return AlarmItemUiState(
            alarmWithDetails = details,
            nextOccurrence = nextOccurrence,
            formattedTime = formattedTime,
            formattedRepeat = formattedRepeat,
            formattedNextOccurrence = formattedNext,
            formattedQuietHours = formattedQuietHours,
            badgeStatus = badgeStatus,
            pauseUntilDate = pauseUntilDate,
            todaySkippedDate = todaySkippedDate
        )
    }

    fun onToggleAlarmRequest(alarm: Alarm, enabled: Boolean) {
        if (!enabled && _uiState.value.confirmOnDisable) {
            _uiState.value = _uiState.value.copy(alarmToDisablePrompt = alarm)
        } else {
            toggleAlarm(alarm.id, enabled)
        }
    }

    fun dismissDisablePrompt() {
        _uiState.value = _uiState.value.copy(alarmToDisablePrompt = null)
    }

    fun toggleAlarm(alarmId: Long, enabled: Boolean) {
        launchAlarmAction {
            repository.toggleAlarm(alarmId, enabled)
            if (enabled) {
                alarmScheduler.scheduleAlarm(alarmId)
            } else {
                alarmScheduler.cancelAlarm(alarmId)
            }
            dismissDisablePrompt()
        }
    }

    fun skipToday(alarm: Alarm) {
        launchAlarmAction {
            val today = LocalDate.now()
            repository.skipToday(alarm.id)
            alarmScheduler.cancelAlarm(alarm.id)
            alarmScheduler.scheduleAlarm(alarm.id)

            _undoEvents.emit(
                UndoEvent.AlarmSkipped(
                    alarmId = alarm.id,
                    alarmTitle = alarm.title.takeIf { it.isNotBlank() },
                    skippedDate = today,
                    message = UiText.Resource(R.string.snackbar_all_skipped_today)
                )
            )
            dismissDisablePrompt()
        }
    }

    fun skipNextOccurrence(alarm: Alarm) {
        launchAlarmAction {
            val nextOccurrence = repository.getNextOccurrence(alarm.id, LocalDateTime.now())
            if (nextOccurrence != null) {
                val skipDate = nextOccurrence.toLocalDate()
                repository.skipOccurrence(alarm.id, skipDate)
                alarmScheduler.cancelAlarm(alarm.id)
                alarmScheduler.scheduleAlarm(alarm.id)

                _undoEvents.emit(
                    UndoEvent.AlarmSkipped(
                        alarmId = alarm.id,
                        alarmTitle = alarm.title.takeIf { it.isNotBlank() },
                        skippedDate = skipDate,
                        message = UiText.Resource(
                            R.string.snackbar_next_skipped,
                            UiText.FormattedTime(alarm.time, _uiState.value.use24HourFormat)
                        )
                    )
                )
            }
            dismissDisablePrompt()
        }
    }

    fun undoSkip(alarmId: Long, date: LocalDate) {
        launchAlarmAction {
            repository.undoSkip(alarmId, date)
            alarmScheduler.scheduleAlarm(alarmId)
        }
    }

    fun openPausePrompt(alarm: Alarm) {
        _uiState.value = _uiState.value.copy(alarmToPausePrompt = alarm)
    }

    fun dismissPausePrompt() {
        _uiState.value = _uiState.value.copy(alarmToPausePrompt = null)
    }

    fun pauseUntil(alarmId: Long, endDate: LocalDate, reason: String? = null) {
        launchAlarmAction {
            repository.pauseUntil(alarmId, endDate, reason)
            alarmScheduler.scheduleAlarm(alarmId)
            dismissPausePrompt()
        }
    }

    fun clearPauses(alarmId: Long) {
        launchAlarmAction {
            repository.clearPauses(alarmId)
            alarmScheduler.scheduleAlarm(alarmId)
        }
    }

    fun deleteAlarm(alarmId: Long) {
        launchAlarmAction {
            alarmScheduler.cancelAlarm(alarmId)
            repository.deleteAlarm(alarmId)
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
                if (error is CancellationException) throw error
                _uiState.value = _uiState.value.copy(
                    errorMessage = UiText.Resource(R.string.error_update_alarm)
                )
            }
        }
    }
}

/** Refresh date-sensitive UI after midnight or when an alarm time passes. */
internal fun alarmClockTicks() = flow {
    while (true) {
        emit(LocalDateTime.now())
        delay(30_000)
    }
}
