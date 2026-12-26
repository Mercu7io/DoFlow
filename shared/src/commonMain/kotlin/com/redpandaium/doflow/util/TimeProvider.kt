package com.redpandaium.doflow.util

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus

expect fun currentEpochMillis(): Long
expect fun currentTimeZoneId(): String
expect fun currentTimeZoneOffsetMinutes(): Int
expect fun epochMillisToLocalDate(millis: Long): LocalDate
expect fun localDateToEpochMillisStartOfDay(date: LocalDate): Long
expect fun localDateTimeToEpochMillis(date: LocalDate, hour: Int, minute: Int): Long
expect fun formatLocalDateTimeShort(millis: Long): String
expect fun formatTimeHHmm(millis: Long): String

object DateHelpers {
    fun today(): LocalDate = epochMillisToLocalDate(currentEpochMillis())

    fun todayIso(): String = today().toString()

    fun tomorrowIso(): String = today().plus(1, DateTimeUnit.DAY).toString()

    fun dayStartMillis(date: LocalDate = today()): Long = localDateToEpochMillisStartOfDay(date)

    fun isoDayStartMillis(dateIso: String): Long =
        localDateToEpochMillisStartOfDay(parseIsoDateOrNull(dateIso) ?: today())

    fun formatShortIsoDate(dateIso: String): String {
        val parsed = parseIsoDateOrNull(dateIso) ?: return dateIso
        return com.redpandaium.doflow.platform.PlatformDateFormatter.formatShortDate(parsed)
    }

    fun parseIsoDateOrNull(value: String?): LocalDate? {
        if (value.isNullOrBlank()) return null
        return runCatching { LocalDate.parse(value.trim()) }.getOrNull()
    }

    fun isValidTimeHHmm(value: String?): Boolean {
        if (value.isNullOrBlank()) return false
        val parts = value.trim().split(":")
        if (parts.size != 2) return false
        val hour = parts[0].toIntOrNull() ?: return false
        val minute = parts[1].toIntOrNull() ?: return false
        return parts[0].length == 2 && parts[1].length == 2 && hour in 0..23 && minute in 0..59
    }

    fun isOverdue(dueDateIso: String?, isCompleted: Boolean, today: LocalDate = today()): Boolean {
        if (isCompleted || dueDateIso.isNullOrBlank()) return false
        val parsed = parseIsoDateOrNull(dueDateIso) ?: return false
        return parsed < today
    }

    fun isToday(dueDateIso: String?, today: LocalDate = today()): Boolean {
        val parsed = parseIsoDateOrNull(dueDateIso) ?: return false
        return parsed == today
    }

    fun isTomorrow(dueDateIso: String?, today: LocalDate = today()): Boolean {
        val parsed = parseIsoDateOrNull(dueDateIso) ?: return false
        return parsed == today.plus(1, DateTimeUnit.DAY)
    }

    fun isThisWeek(dueDateIso: String?, today: LocalDate = today()): Boolean {
        val parsed = parseIsoDateOrNull(dueDateIso) ?: return false
        val weekEnd = today.plus(7, DateTimeUnit.DAY)
        return parsed > today.plus(1, DateTimeUnit.DAY) && parsed <= weekEnd
    }
}
