package com.redpandaium.doflow.platform

import kotlinx.datetime.LocalDate

expect object PlatformDateFormatter {
    fun formatShortDate(date: LocalDate): String
    fun formatMonthYear(year: Int, month: Int): String
    fun weekdayShortLabels(): List<String>
}
