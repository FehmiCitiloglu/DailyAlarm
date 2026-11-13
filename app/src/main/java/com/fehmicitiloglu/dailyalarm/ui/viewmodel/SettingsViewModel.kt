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

    val defaultSoundUri: StateFlow<String?> = settingsRepository.defaultSoundUri
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val use24HourFormat: StateFlow<Boolean> = settingsRepository.use24HourFormat
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), settingsRepository.isDevice24HourFormat())

    val themeMode: StateFlow<String> = settingsRepository.themeMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "SYSTEM")

    val selectedLanguage: StateFlow<String> = settingsRepository.selectedLanguage
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), settingsRepository.getSelectedLanguage())

    val confirmOnDisable: StateFlow<Boolean> = settingsRepository.confirmOnDisable
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    fun setDefaultSnoozeMinutes(minutes: Int) {
        viewModelScope.launch {
            settingsRepository.setDefaultSnoozeMinutes(minutes)
        }
    }

    fun setDefaultSoundUri(soundUri: String?) {
        viewModelScope.launch {
            settingsRepository.setDefaultSoundUri(soundUri)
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

    fun setSelectedLanguage(languageTag: String) {
        settingsRepository.setSelectedLanguage(languageTag)
    }

    fun setConfirmOnDisable(confirm: Boolean) {
        viewModelScope.launch {
            settingsRepository.setConfirmOnDisable(confirm)
        }
    }
}
