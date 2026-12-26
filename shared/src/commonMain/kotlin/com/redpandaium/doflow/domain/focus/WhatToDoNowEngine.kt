package com.redpandaium.doflow.domain.focus

import com.redpandaium.doflow.domain.calendar.CalendarAgendaBuilder
import com.redpandaium.doflow.domain.model.CalendarEventItem
import com.redpandaium.doflow.domain.model.TaskItem
import com.redpandaium.doflow.util.DateHelpers
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus

enum class FreeWindowSource {
    BEFORE_EVENT,
    BEFORE_TASK,
    BUSY_UNTIL,
    OPEN_SCHEDULE
}

data class FreeWindowInfo(
    val availableMinutes: Int,
    val source: FreeWindowSource,
    val nextTitle: String? = null,
    val nextTimeHhMm: String? = null,
    val busyUntilHhMm: String? = null
)

enum class SuggestionReason {
    OVERDUE,
    DUE_TODAY,
    IN_MY_DAY,
    URGENT,
    HIGH_PRIORITY,
    IMPORTANT,
    FITS_WINDOW,
    QUICK_WIN,
    ALMOST_DONE,
    LONG_TERM_NUDGE
}

data class WhatToDoRecommendation(
    val task: TaskItem,
    val estimatedMinutes: Int,
    val isEstimatedFallback: Boolean,
    val score: Int,
    val reasons: List<SuggestionReason>
)

/**
 * Pure offline-first recommendation engine for "What to Do Now".
 * Detects remaining free time from today's timed events/tasks and ranks up to 5 fitting tasks.
 */
object WhatToDoNowEngine {

    private const val DAY_MS = 24L * 3_600_000L
    private const val DEFAULT_FALLBACK_MINUTES = 15

    fun detectFreeWindow(
        nowMinutesOfDay: Int,
        todayIso: String,
        tasks: List<TaskItem>,
        events: List<CalendarEventItem>,
        bufferMinutes: Int = 5,
        defaultOpenMinutes: Int = 60
    ): FreeWindowInfo {
        data class Block(
            val startMin: Int,
            val endMin: Int,
            val title: String,
            val timeLabel: String,
            val isEvent: Boolean
        )

        val blocks = mutableListOf<Block>()
        events.forEach { ev ->
            if (ev.allDay) return@forEach
            val endIso = ev.endDate ?: ev.startDate
            if (todayIso < ev.startDate || todayIso > endIso) return@forEach
            val startStr = CalendarAgendaBuilder.normalizeTime(ev.startTime) ?: return@forEach
            val startMin = hhMmToMinutes(startStr) ?: return@forEach
            val endStr = CalendarAgendaBuilder.normalizeTime(ev.endTime)
            val endMin = endStr?.let { hhMmToMinutes(it) }?.takeIf { it > startMin } ?: (startMin + 60)
            blocks += Block(startMin, endMin, ev.summary, startStr, isEvent = true)
        }
        tasks.forEach { task ->
            if (task.isCompleted || task.dueDate != todayIso) return@forEach
            val startStr = CalendarAgendaBuilder.normalizeTime(task.dueTime) ?: return@forEach
            val startMin = hhMmToMinutes(startStr) ?: return@forEach
            val dur = (task.estimateMinutes ?: 30).coerceIn(5, 240)
            blocks += Block(startMin, startMin + dur, task.title, startStr, isEvent = false)
        }

        val ongoing = blocks.firstOrNull { nowMinutesOfDay >= it.startMin && nowMinutesOfDay < it.endMin }
        val next = blocks
            .filter { it.startMin > nowMinutesOfDay }
            .minByOrNull { it.startMin }

        if (ongoing != null) {
            val busyEndLabel = formatMinutesHhMm(ongoing.endMin)
            return FreeWindowInfo(
                availableMinutes = defaultOpenMinutes,
                source = FreeWindowSource.BUSY_UNTIL,
                nextTitle = ongoing.title,
                nextTimeHhMm = busyEndLabel,
                busyUntilHhMm = busyEndLabel
            )
        }

        if (next != null) {
            val rawGap = (next.startMin - nowMinutesOfDay).coerceAtLeast(0)
            val buffered = if (rawGap > bufferMinutes + 5) rawGap - bufferMinutes else rawGap
            return FreeWindowInfo(
                availableMinutes = buffered.coerceAtLeast(5),
                source = if (next.isEvent) FreeWindowSource.BEFORE_EVENT else FreeWindowSource.BEFORE_TASK,
                nextTitle = next.title,
                nextTimeHhMm = next.timeLabel
            )
        }

        return FreeWindowInfo(
            availableMinutes = defaultOpenMinutes,
            source = FreeWindowSource.OPEN_SCHEDULE
        )
    }

    fun recommendTasks(
        availableMinutes: Int,
        todayIso: String,
        nowEpochMillis: Long,
        openTasks: List<TaskItem>,
        defaultFallbackMinutes: Int = DEFAULT_FALLBACK_MINUTES,
        limit: Int = 5,
        excludedTaskIds: Set<String> = emptySet()
    ): List<WhatToDoRecommendation> {
        if (availableMinutes < 1 || limit <= 0) return emptyList()
        val todayDate = DateHelpers.parseIsoDateOrNull(todayIso)
        val tomorrowIso = todayDate?.plus(DatePeriod(days = 1))?.toString()
        val weekAheadIso = todayDate?.plus(DatePeriod(days = 7))?.toString()
        val twoWeeksAheadIso = todayDate?.plus(DatePeriod(days = 14))?.toString()

        val scored = openTasks.mapNotNull { task ->
            if (task.isCompleted || task.id in excludedTaskIds) return@mapNotNull null

            val explicitEst = task.estimateMinutes?.takeIf { it > 0 }
            val fallbackEst = if (task.subtasks.count { !it.isCompleted } >= 2) {
                (defaultFallbackMinutes + 10).coerceAtMost(45)
            } else {
                defaultFallbackMinutes.coerceIn(5, 60)
            }
            val effectiveEst = explicitEst ?: fallbackEst
            if (effectiveEst > availableMinutes) return@mapNotNull null

            var score = 0
            val reasons = mutableListOf<SuggestionReason>()

            val due = task.dueDate
            when {
                due != null && due < todayIso -> {
                    score += 75
                    reasons += SuggestionReason.OVERDUE
                }
                due == todayIso -> {
                    score += 45
                    reasons += SuggestionReason.DUE_TODAY
                }
                tomorrowIso != null && due == tomorrowIso -> {
                    score += 20
                }
                weekAheadIso != null && due != null && due <= weekAheadIso -> {
                    score += 10
                }
            }

            if (task.isMyDay && due != todayIso) {
                score += 25
                reasons += SuggestionReason.IN_MY_DAY
            }

            when (task.priority) {
                1 -> {
                    score += 50
                    reasons += SuggestionReason.URGENT
                }
                2 -> {
                    score += 35
                    reasons += SuggestionReason.HIGH_PRIORITY
                }
                3 -> score += 15
            }
            if (task.isImportant && task.priority > 2) {
                score += 25
                reasons += SuggestionReason.IMPORTANT
            }

            val ratio = effectiveEst.toFloat() / availableMinutes.toFloat()
            if (availableMinutes <= 20 && effectiveEst <= 15) {
                score += 20
                reasons += SuggestionReason.QUICK_WIN
            } else if (ratio in 0.5f..1.0f) {
                score += 12
                reasons += SuggestionReason.FITS_WINDOW
            }

            if (task.totalSteps > 0 && task.completedSteps in 1 until task.totalSteps) {
                score += 15
                reasons += SuggestionReason.ALMOST_DONE
            }

            val isLongTermCandidate = due == null || (twoWeeksAheadIso != null && due > twoWeeksAheadIso)
            val ageAnchor = maxOf(task.updatedAt, task.createdAt)
            val staleDays = if (ageAnchor > 0L && nowEpochMillis > ageAnchor) {
                (nowEpochMillis - ageAnchor) / DAY_MS
            } else {
                0L
            }
            if (isLongTermCandidate && staleDays >= 14L) {
                score += 20
                reasons += SuggestionReason.LONG_TERM_NUDGE
            } else if (isLongTermCandidate && staleDays >= 7L) {
                score += 12
                reasons += SuggestionReason.LONG_TERM_NUDGE
            }

            if (explicitEst != null) {
                score += 5
            }

            WhatToDoRecommendation(
                task = task,
                estimatedMinutes = effectiveEst,
                isEstimatedFallback = explicitEst == null,
                score = score,
                reasons = reasons.take(3)
            )
        }.sortedWith(
            compareByDescending<WhatToDoRecommendation> { it.score }
                .thenBy { it.estimatedMinutes }
                .thenBy { it.task.position }
        )

        if (scored.size <= limit || availableMinutes < 30 || limit < 3) {
            return scored.take(limit)
        }

        // Reserve at most 1 slot for a neglected long-term goal so it doesn't starve behind urgent chores
        val top = scored.take(limit).toMutableList()
        val hasLongTerm = top.any { SuggestionReason.LONG_TERM_NUDGE in it.reasons }
        if (!hasLongTerm) {
            val bestLongTerm = scored.drop(limit).firstOrNull { SuggestionReason.LONG_TERM_NUDGE in it.reasons }
            if (bestLongTerm != null) {
                top[top.lastIndex] = bestLongTerm
            }
        }
        return top
    }

    private fun hhMmToMinutes(hhMm: String): Int? {
        val parts = hhMm.split(":")
        if (parts.size != 2) return null
        val h = parts[0].toIntOrNull()?.takeIf { it in 0..23 } ?: return null
        val m = parts[1].toIntOrNull()?.takeIf { it in 0..59 } ?: return null
        return h * 60 + m
    }

    private fun formatMinutesHhMm(totalMinutes: Int): String {
        val clamped = totalMinutes.mod(24 * 60)
        val h = clamped / 60
        val m = clamped % 60
        return "${h.toString().padStart(2, '0')}:${m.toString().padStart(2, '0')}"
    }
}
