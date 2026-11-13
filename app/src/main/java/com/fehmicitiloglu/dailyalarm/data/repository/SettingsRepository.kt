package com.fehmicitiloglu.dailyalarm.data.repository

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.format.DateFormat
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.fehmicitiloglu.dailyalarm.util.AlarmSoundHelper
import com.fehmicitiloglu.dailyalarm.util.AppLocaleHelper
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "daily_alarm_settings")

class SettingsRepository(private val context: Context) {

    private object PreferencesKeys {
        val DEFAULT_SNOOZE_MINUTES = intPreferencesKey("default_snooze_minutes")
        val DEFAULT_SOUND_URI = stringPreferencesKey("default_sound_uri")
        val USE_24_HOUR_FORMAT = booleanPreferencesKey("use_24_hour_format")
        val THEME_MODE = stringPreferencesKey("theme_mode") // "SYSTEM", "LIGHT", "DARK"
        val CONFIRM_ON_DISABLE = booleanPreferencesKey("confirm_on_disable")
    }

    fun isDevice24HourFormat(): Boolean = DateFormat.is24HourFormat(context)

    fun getSelectedLanguage(): String = AppLocaleHelper.getSelectedLanguage(context)

    fun setSelectedLanguage(languageTag: String) {
        AppLocaleHelper.setSelectedLanguage(context, languageTag)
        languageState.value = AppLocaleHelper.getSelectedLanguage(context)
    }

    val selectedLanguage: Flow<String> = languageState
        .onStart { emit(AppLocaleHelper.getSelectedLanguage(context)) }
        .distinctUntilChanged()

    private fun device24HourFormatFlow(): Flow<Boolean> = callbackFlow {
        trySend(isDevice24HourFormat())
        val resolver = context.contentResolver
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(isDevice24HourFormat())
            }
        }
        val registered = runCatching {
            resolver.registerContentObserver(
                Settings.System.getUriFor(Settings.System.TIME_12_24),
                false,
                observer
            )
            true
        }.getOrDefault(false)
        val refreshJob = launch {
            systemFormatRefresh.collect {
                trySend(isDevice24HourFormat())
            }
        }
        awaitClose {
            refreshJob.cancel()
            if (registered) {
                runCatching { resolver.unregisterContentObserver(observer) }
            }
        }
    }.distinctUntilChanged()

    val defaultSnoozeMinutes: Flow<Int> = context.dataStore.data.map { preferences ->
        preferences[PreferencesKeys.DEFAULT_SNOOZE_MINUTES] ?: 5
    }

    val defaultSoundUri: Flow<String?> = context.dataStore.data.map { preferences ->
        AlarmSoundHelper.normalizeSoundUri(preferences[PreferencesKeys.DEFAULT_SOUND_URI])
    }.distinctUntilChanged()

    val use24HourFormat: Flow<Boolean> = combine(
        context.dataStore.data,
        device24HourFormatFlow()
    ) { preferences, device24Hour ->
        preferences[PreferencesKeys.USE_24_HOUR_FORMAT] ?: device24Hour
    }.distinctUntilChanged()

    val themeMode: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[PreferencesKeys.THEME_MODE] ?: "SYSTEM"
    }

    val confirmOnDisable: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[PreferencesKeys.CONFIRM_ON_DISABLE] ?: true
    }

    suspend fun setDefaultSnoozeMinutes(minutes: Int) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.DEFAULT_SNOOZE_MINUTES] = minutes
        }
    }

    suspend fun setDefaultSoundUri(soundUri: String?) {
        val normalized = AlarmSoundHelper.normalizeSoundUri(soundUri)
        context.dataStore.edit { preferences ->
            if (normalized == null) {
                preferences.remove(PreferencesKeys.DEFAULT_SOUND_URI)
            } else {
                preferences[PreferencesKeys.DEFAULT_SOUND_URI] = normalized
            }
        }
    }

    suspend fun setUse24HourFormat(use24Hour: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.USE_24_HOUR_FORMAT] = use24Hour
        }
    }

    internal suspend fun clearUse24HourFormatOverride() {
        context.dataStore.edit { preferences ->
            preferences.remove(PreferencesKeys.USE_24_HOUR_FORMAT)
        }
    }

    suspend fun setThemeMode(mode: String) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.THEME_MODE] = mode
        }
    }

    suspend fun setConfirmOnDisable(confirm: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.CONFIRM_ON_DISABLE] = confirm
        }
    }

    fun refreshDeviceTimeFormat() {
        systemFormatRefresh.tryEmit(Unit)
    }

    companion object {
        private val systemFormatRefresh = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
        private val languageState = MutableStateFlow(AppLocaleHelper.LANGUAGE_SYSTEM)
    }
}
