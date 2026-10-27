package com.fehmicitiloglu.dailyalarm.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fehmicitiloglu.dailyalarm.data.repository.SettingsRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val settingsRepository: SettingsRepository
) : ViewModel() {

    val defaultSnoozeMinutes: StateFlow<Int> = settingsRepository.defaultSnoozeMinutes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 5)

    val use24HourFormat: StateFlow<Boolean> = settingsRepository.use24HourFormat
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val themeMode: StateFlow<String> = settingsRepository.themeMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "SYSTEM")

    val confirmOnDisable: StateFlow<Boolean> = settingsRepository.confirmOnDisable
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    fun setDefaultSnoozeMinutes(minutes: Int) {
        viewModelScope.launch {
            settingsRepository.setDefaultSnoozeMinutes(minutes)
        }
    }

    fun setUse24HourFormat(use24Hour: Boolean) {
        viewModelScope.launch {
            settingsRepository.setUse24HourFormat(use24Hour)
        }
    }

    fun setThemeMode(mode: String) {
        viewModelScope.launch {
            settingsRepository.setThemeMode(mode)
        }
    }

    fun setConfirmOnDisable(confirm: Boolean) {
        viewModelScope.launch {
            settingsRepository.setConfirmOnDisable(confirm)
        }
    }
}
