package com.redpandaium.doflow.platform

import kotlinx.datetime.LocalDate
import kotlinx.datetime.number
import java.time.DayOfWeek
import java.time.YearMonth
import java.time.chrono.IsoChronology
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale

actual object PlatformDateFormatter {

    actual fun formatShortDate(date: LocalDate): String = runCatching {
        val locale = Locale.getDefault()
        val rawPattern = DateTimeFormatterBuilder.getLocalizedDateTimePattern(
            FormatStyle.SHORT,
            null,
            IsoChronology.INSTANCE,
            locale
        )
        // Ensure full 4-digit year (e.g. dd/MM/yyyy instead of dd/MM/yy)
        val fullYearPattern = Regex("y+").replace(rawPattern, "yyyy")
        val paddedPattern = fullYearPattern
            .replace(Regex("(?<!M)M(?!M)"), "MM")
            .replace(Regex("(?<!d)d(?!d)"), "dd")
        java.time.LocalDate.of(date.year, date.month.number, date.day)
            .format(DateTimeFormatter.ofPattern(paddedPattern, locale))
    }.getOrElse { date.toString() }

    actual fun formatMonthYear(year: Int, month: Int): String = runCatching {
        val locale = Locale.getDefault()
        val formatted = YearMonth.of(year, month)
            .format(DateTimeFormatter.ofPattern("LLLL yyyy", locale))
        formatted.replaceFirstChar { ch ->
            if (ch.isLowerCase()) ch.titlecase(locale) else ch.toString()
        }
    }.getOrElse { "$year-${month.toString().padStart(2, '0')}" }

    actual fun weekdayShortLabels(): List<String> = runCatching {
        val locale = Locale.getDefault()
        DayOfWeek.entries.map { dow ->
            dow.getDisplayName(TextStyle.NARROW, locale).uppercase(locale)
        }
    }.getOrElse { listOf("M", "T", "W", "T", "F", "S", "S") }
}
