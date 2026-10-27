package com.fehmicitiloglu.dailyalarm.ui.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable
data object AlarmsNavKey : NavKey

@Serializable
data object UpcomingNavKey : NavKey

@Serializable
data object SettingsNavKey : NavKey

@Serializable
data class AddEditAlarmNavKey(val alarmId: Long? = null) : NavKey
