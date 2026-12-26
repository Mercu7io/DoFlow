package com.redpandaium.doflow.util

import kotlinx.datetime.LocalDate
import kotlinx.datetime.number
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.LocalDate as JavaLocalDate

actual fun currentEpochMillis(): Long = System.currentTimeMillis()

actual fun currentTimeZoneId(): String = ZoneId.systemDefault().id

actual fun currentTimeZoneOffsetMinutes(): Int =
    (ZoneId.systemDefault().rules.getOffset(Instant.now()).totalSeconds / 60).coerceIn(-840, 840)

actual fun epochMillisToLocalDate(millis: Long): LocalDate {
    val jDate = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate()
    return LocalDate(jDate.year, jDate.monthValue, jDate.dayOfMonth)
}

actual fun localDateToEpochMillisStartOfDay(date: LocalDate): Long {
    val jDate = JavaLocalDate.of(date.year, date.month.number, date.day)
    return jDate.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
}

actual fun localDateTimeToEpochMillis(date: LocalDate, hour: Int, minute: Int): Long {
    val jDate = JavaLocalDate.of(date.year, date.month.number, date.day)
    return jDate.atTime(hour.coerceIn(0, 23), minute.coerceIn(0, 59))
        .atZone(ZoneId.systemDefault())
        .toInstant()
        .toEpochMilli()
}

actual fun formatLocalDateTimeShort(millis: Long): String {
    val zdt = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
    return zdt.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))
}

actual fun formatTimeHHmm(millis: Long): String {
    val zdt = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
    return zdt.format(DateTimeFormatter.ofPattern("HH:mm"))
}
