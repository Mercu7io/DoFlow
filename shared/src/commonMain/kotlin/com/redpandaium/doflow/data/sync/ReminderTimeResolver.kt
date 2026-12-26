package com.redpandaium.doflow.data.sync

import com.redpandaium.doflow.data.remote.dto.ReminderDto
import com.redpandaium.doflow.util.DateHelpers
import com.redpandaium.doflow.util.localDateTimeToEpochMillis

/**
 * Resolves OpenTodo reminder records (absolute, relative, deadline, and location kinds)
 * into a local epoch-millisecond trigger instant, skipping location-only reminders.
 */
object ReminderTimeResolver {
    private const val DEFAULT_DATE_ONLY_HOUR = 9
    private const val DEFAULT_DATE_ONLY_MINUTE = 0
    private val LOCATION_KINDS = setOf("arrive", "leave")

    fun isLocationKind(kind: String?): Boolean =
        kind != null && kind.lowercase() in LOCATION_KINDS

    fun resolveFireAtMillis(
        kind: String,
        fireAt: Long?,
        offsetMinutes: Int?,
        dueDate: String?,
        dueTime: String?,
        deadline: String?,
        dismissedAt: Long? = null,
        deletedAt: Long? = null
    ): Long? {
        if (deletedAt != null || dismissedAt != null) return null
        val normalizedKind = kind.lowercase()
        if (normalizedKind in LOCATION_KINDS) return null
        if (fireAt != null && fireAt > 0L) return fireAt

        val offsetMs = (offsetMinutes ?: 0).toLong() * 60_000L
        return when (normalizedKind) {
            "relative" -> resolveDateTimeWithOffset(dueDate, dueTime, offsetMs)
            "deadline" -> resolveDateTimeWithOffset(deadline, null, offsetMs)
            else -> null
        }
    }

    fun resolveFireAtMillis(
        dto: ReminderDto,
        dueDate: String?,
        dueTime: String?,
        deadline: String?
    ): Long? = resolveFireAtMillis(
        kind = dto.kind,
        fireAt = dto.fireAt,
        offsetMinutes = dto.offsetMinutes,
        dueDate = dueDate,
        dueTime = dueTime,
        deadline = deadline,
        dismissedAt = dto.dismissedAt,
        deletedAt = dto.deletedAt
    )

    private fun resolveDateTimeWithOffset(
        dateIso: String?,
        timeHHmm: String?,
        offsetMs: Long
    ): Long? {
        val date = DateHelpers.parseIsoDateOrNull(dateIso) ?: return null
        val (hour, minute) = if (DateHelpers.isValidTimeHHmm(timeHHmm)) {
            val parts = timeHHmm!!.trim().split(":")
            parts[0].toInt() to parts[1].toInt()
        } else {
            DEFAULT_DATE_ONLY_HOUR to DEFAULT_DATE_ONLY_MINUTE
        }
        return localDateTimeToEpochMillis(date, hour, minute) + offsetMs
    }
}
