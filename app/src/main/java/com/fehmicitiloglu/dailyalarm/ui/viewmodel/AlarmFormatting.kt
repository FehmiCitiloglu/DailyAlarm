package com.fehmicitiloglu.dailyalarm.ui.viewmodel

fun formatInterval(minutes: Int): String {
    val hours = minutes / 60
    val remainder = minutes % 60
    val duration = listOfNotNull(
        hours.takeIf { it > 0 }?.let { "$it h" },
        remainder.takeIf { it > 0 }?.let { "$it min" }
    ).joinToString(" ")
    return "Every $duration"
}
