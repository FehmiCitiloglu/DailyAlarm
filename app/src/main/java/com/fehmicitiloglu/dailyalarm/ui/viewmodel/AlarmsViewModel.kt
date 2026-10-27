package com.fehmicitiloglu.dailyalarm.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fehmicitiloglu.dailyalarm.domain.calculator.NextAlarmCalculator
import com.fehmicitiloglu.dailyalarm.domain.model.Alarm
import com.fehmicitiloglu.dailyalarm.domain.model.AlarmWithDetails
import com.fehmicitiloglu.dailyalarm.domain.model.ExceptionType
import com.fehmicitiloglu.dailyalarm.domain.repository.AlarmRepository
import com.fehmicitiloglu.dailyalarm.data.repository.SettingsRepository
import com.fehmicitiloglu.dailyalarm.scheduler.AlarmScheduler
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

enum class AlarmBadgeStatus {
    ACTIVE,
    SKIPPED_TODAY,
    PAUSED,
    DISABLED
}

data class AlarmItemUiState(
    val alarmWithDetails: AlarmWithDetails,
    val nextOccurrence: LocalDateTime?,
    val formattedTime: String,
    val formattedRepeat: String,
    val formattedNextOccurrence: String,
    val badgeStatus: AlarmBadgeStatus,
    val pauseUntilDate: LocalDate? = null,
    val todaySkippedDate: LocalDate? = null
)

data class AlarmsUiState(
    val alarmItems: List<AlarmItemUiState> = emptyList(),
    val use24HourFormat: Boolean = false,
    val confirmOnDisable: Boolean = true,
    val showImAwakeDialog: Boolean = false,
    val alarmToDisablePrompt: Alarm? = null,
    val alarmToPausePrompt: Alarm? = null,
    val isLoading: Boolean = false,
    val errorMessage: String? = null
)

sealed interface UndoEvent {
    data class AlarmSkipped(
        val alarmId: Long,
        val alarmTitle: String,
        val skippedDate: LocalDate,
        val message: String
    ) : UndoEvent
}

enum class ImAwakeAction {
    SKIP_TODAY_NEXT,
    SKIP_UNTIL_NOON,
    KEEP_ALARMS
}

class AlarmsViewModel(
    private val repository: AlarmRepository,
    private val settingsRepository: SettingsRepository,
    private val alarmScheduler: AlarmScheduler
) : ViewModel() {

    private val _uiState = MutableStateFlow(AlarmsUiState(isLoading = true))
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
        val formattedTime = formatTime(alarm.time, use24Hour)
        val formattedRepeat = formatRepeatDays(alarm.repeatDays)

        if (!alarm.enabled) {
            return AlarmItemUiState(
                alarmWithDetails = details,
                nextOccurrence = null,
                formattedTime = formattedTime,
                formattedRepeat = formattedRepeat,
                formattedNextOccurrence = "Disabled",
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
        val formattedNext: String
        var pauseUntilDate: LocalDate? = null
        var todaySkippedDate: LocalDate? = null

        when {
            todayException != null && activePause == null -> {
                badgeStatus = AlarmBadgeStatus.SKIPPED_TODAY
                todaySkippedDate = today
                formattedNext = if (nextOccurrence != null) {
                    "Today skipped • Next: ${formatDateTime(nextOccurrence, use24Hour)}"
                } else {
                    "Today skipped"
                }
            }
            activePause != null -> {
                badgeStatus = AlarmBadgeStatus.PAUSED
                pauseUntilDate = activePause.endDate
                val formattedEndDate = activePause.endDate.format(DateTimeFormatter.ofPattern("MMM d"))
                formattedNext = if (nextOccurrence != null) {
                    "Paused until $formattedEndDate • Next: ${formatDateTime(nextOccurrence, use24Hour)}"
                } else {
                    "Paused until $formattedEndDate"
                }
            }
            else -> {
                badgeStatus = AlarmBadgeStatus.ACTIVE
                formattedNext = if (nextOccurrence != null) {
                    "Next: ${formatDateTime(nextOccurrence, use24Hour)}"
                } else {
                    "No upcoming alarm"
                }
            }
        }

        return AlarmItemUiState(
            alarmWithDetails = details,
            nextOccurrence = nextOccurrence,
            formattedTime = formattedTime,
            formattedRepeat = formattedRepeat,
            formattedNextOccurrence = formattedNext,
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
            alarmScheduler.scheduleAlarm(alarm.id)

            val formattedTime = formatTime(alarm.time, _uiState.value.use24HourFormat)
            _undoEvents.emit(
                UndoEvent.AlarmSkipped(
                    alarmId = alarm.id,
                    alarmTitle = alarm.title.ifBlank { "Alarm" },
                    skippedDate = today,
                    message = "Today's $formattedTime alarm skipped."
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
                alarmScheduler.scheduleAlarm(alarm.id)

                val formattedTime = formatTime(alarm.time, _uiState.value.use24HourFormat)
                _undoEvents.emit(
                    UndoEvent.AlarmSkipped(
                        alarmId = alarm.id,
                        alarmTitle = alarm.title.ifBlank { "Alarm" },
                        skippedDate = skipDate,
                        message = "Next $formattedTime alarm skipped."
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

    fun showImAwakeDialog() {
        _uiState.value = _uiState.value.copy(showImAwakeDialog = true)
    }

    fun dismissImAwakeDialog() {
        _uiState.value = _uiState.value.copy(showImAwakeDialog = false)
    }

    fun handleImAwakeAction(action: ImAwakeAction) {
        dismissImAwakeDialog()
        if (action == ImAwakeAction.KEEP_ALARMS) return

        launchAlarmAction {
            val today = LocalDate.now()
            val activeTodayItems = _uiState.value.alarmItems.filter {
                it.alarmWithDetails.alarm.enabled &&
                it.badgeStatus == AlarmBadgeStatus.ACTIVE &&
                it.nextOccurrence?.toLocalDate() == today
            }

            when (action) {
                ImAwakeAction.SKIP_TODAY_NEXT -> {
                    activeTodayItems.minByOrNull { it.nextOccurrence ?: LocalDateTime.MAX }?.let { item ->
                        skipToday(item.alarmWithDetails.alarm)
                    }
                }
                ImAwakeAction.SKIP_UNTIL_NOON -> {
                    val noon = LocalTime.of(12, 0)
                    activeTodayItems.filter { it.alarmWithDetails.alarm.time.isBefore(noon) }
                        .forEach { item ->
                            repository.skipToday(item.alarmWithDetails.alarm.id)
                            alarmScheduler.scheduleAlarm(item.alarmWithDetails.alarm.id)
                        }
                }
                ImAwakeAction.KEEP_ALARMS -> {}
            }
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
                    errorMessage = "Could not update the alarm. Check alarm permissions and try again."
                )
            }
        }
    }

    private fun formatTime(time: LocalTime, use24Hour: Boolean): String {
        val pattern = if (use24Hour) "HH:mm" else "h:mm a"
        return time.format(DateTimeFormatter.ofPattern(pattern))
    }

    private fun formatDateTime(dateTime: LocalDateTime, use24Hour: Boolean): String {
        val today = LocalDate.now()
        val timeStr = formatTime(dateTime.toLocalTime(), use24Hour)
        return when (dateTime.toLocalDate()) {
            today -> "Today at $timeStr"
            today.plusDays(1) -> "Tomorrow at $timeStr"
            else -> "${dateTime.format(DateTimeFormatter.ofPattern("EEE, MMM d"))} at $timeStr"
        }
    }

    private fun formatRepeatDays(repeatDays: Set<DayOfWeek>): String {
        if (repeatDays.isEmpty()) return "Once"
        if (repeatDays.size == 7) return "Every day"
        val weekdays = setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY)
        if (repeatDays == weekdays) return "Weekdays"
        val weekends = setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)
        if (repeatDays == weekends) return "Weekends"

        return repeatDays.sortedBy { it.value }
            .joinToString(" ") { it.getDisplayName(TextStyle.SHORT, Locale.getDefault()) }
    }
}

/** Refresh date-sensitive UI after midnight or when an alarm time passes. */
internal fun alarmClockTicks() = flow {
    while (true) {
        emit(LocalDateTime.now())
        delay(30_000)
    }
}
