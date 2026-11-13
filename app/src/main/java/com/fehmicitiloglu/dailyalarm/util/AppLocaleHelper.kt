package com.fehmicitiloglu.dailyalarm.util

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import java.util.Locale

object AppLocaleHelper {
    const val LANGUAGE_SYSTEM = "SYSTEM"
    const val LANGUAGE_EN = "en"
    const val LANGUAGE_TR = "tr"

    private const val PREFS_NAME = "daily_alarm_locale"
    private const val KEY_LANGUAGE = "app_language"

    private fun systemLocale(): Locale {
        val locales = android.content.res.Resources.getSystem().configuration.locales
        return if (!locales.isEmpty) locales[0] else Locale.ENGLISH
    }

    fun getSelectedLanguage(context: Context): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val locales = context.getSystemService(LocaleManager::class.java)?.applicationLocales
            if (locales != null && !locales.isEmpty) {
                val tag = locales.get(0)?.language
                if (tag == LANGUAGE_EN || tag == LANGUAGE_TR) return tag
            }
            return LANGUAGE_SYSTEM
        }
        val stored = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_LANGUAGE, LANGUAGE_SYSTEM)
        return if (stored == LANGUAGE_EN || stored == LANGUAGE_TR) stored else LANGUAGE_SYSTEM
    }

    fun setSelectedLanguage(context: Context, languageTag: String) {
        val normalized = if (languageTag == LANGUAGE_EN || languageTag == LANGUAGE_TR) {
            languageTag
        } else {
            LANGUAGE_SYSTEM
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LANGUAGE, normalized)
            .apply()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val localeManager = context.getSystemService(LocaleManager::class.java)
            val locales = if (normalized == LANGUAGE_SYSTEM) {
                LocaleList.getEmptyLocaleList()
            } else {
                LocaleList.forLanguageTags(normalized)
            }
            localeManager?.applicationLocales = locales
        } else {
            val targetLocale = if (normalized == LANGUAGE_SYSTEM) {
                systemLocale()
            } else {
                Locale.forLanguageTag(normalized)
            }
            Locale.setDefault(targetLocale)
        }
    }

    fun wrapContext(base: Context): Context {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return base
        }
        val selected = base.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_LANGUAGE, LANGUAGE_SYSTEM)
        val targetLocale = if (selected == LANGUAGE_EN || selected == LANGUAGE_TR) {
            Locale.forLanguageTag(selected)
        } else {
            systemLocale()
        }
        Locale.setDefault(targetLocale)
        val config = Configuration(base.resources.configuration)
        config.setLocale(targetLocale)
        config.setLayoutDirection(targetLocale)
        return base.createConfigurationContext(config)
    }

    fun currentLocale(context: Context): Locale {
        val locales = context.resources.configuration.locales
        return if (!locales.isEmpty) locales[0] else systemLocale()
    }
}
