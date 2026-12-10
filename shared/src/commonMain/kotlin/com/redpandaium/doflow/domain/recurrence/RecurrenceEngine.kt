package com.redpandaium.doflow.domain.recurrence

import com.redpandaium.doflow.util.DateHelpers
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.number
import kotlinx.datetime.plus

enum class RecurrencePreset(val rule: String) {
    DAILY("every day"),
    WEEKDAYS("every weekday"),
    WEEKLY("every week"),
    MONTHLY("every month"),
    YEARLY("every year")
}

data class ParsedRecurrence(
    val canonicalRule: String,
    val afterCompletion: Boolean,
    val untilDate: LocalDate?
)

/**
 * Supports the OpenTodo recurrence grammar:
 * `every <pattern> [after completion] [until YYYY-MM-DD | for N times]`
 */
object RecurrenceEngine {
    private val DAY_REGEX = Regex("^every (?:(\\d+) )?days?$")
    private val WEEK_REGEX = Regex("^every (?:(\\d+) )?weeks?$")
    private val WEEKDAY_REGEX = Regex("^every weekday$")
    private val MONTH_REGEX = Regex("^every (?:(\\d+) )?months?$")
    private val YEAR_REGEX = Regex("^every (?:(\\d+) )?years?$")
    private val NAMED_WEEKDAY_REGEX = Regex("^every (?:(\\d+) weeks? on )?(monday|tuesday|wednesday|thursday|friday|saturday|sunday|mon|tue|wed|thu|fri|sat|sun)(?:\\s*,\\s*(monday|tuesday|wednesday|thursday|friday|saturday|sunday|mon|tue|wed|thu|fri|sat|sun))*$")

    private val WEEKDAY_ALIASES = mapOf(
        "mon" to "monday", "monday" to "monday",
        "tue" to "tuesday", "tuesday" to "tuesday",
        "wed" to "wednesday", "wednesday" to "wednesday",
        "thu" to "thursday", "thursday" to "thursday",
        "fri" to "friday", "friday" to "friday",
        "sat" to "saturday", "saturday" to "saturday",
        "sun" to "sunday", "sunday" to "sunday"
    )

    private val DAY_OF_WEEK_MAP = mapOf(
        "monday" to DayOfWeek.MONDAY,
        "tuesday" to DayOfWeek.TUESDAY,
        "wednesday" to DayOfWeek.WEDNESDAY,
        "thursday" to DayOfWeek.THURSDAY,
        "friday" to DayOfWeek.FRIDAY,
        "saturday" to DayOfWeek.SATURDAY,
        "sunday" to DayOfWeek.SUNDAY
    )

    fun canonicalize(rawRule: String): String {
        val collapsed = rawRule.trim().lowercase().replace(Regex("\\s+"), " ")
        return collapsed.replace(Regex("\\b(mon|tue|wed|thu|fri|sat|sun)\\b")) { match ->
            WEEKDAY_ALIASES[match.value] ?: match.value
        }
    }

    fun isValidRule(rawRule: String): Boolean {
        if (rawRule.isBlank() || rawRule.length > 200) return false
        return parse(rawRule) != null
    }

    fun parse(rawRule: String): ParsedRecurrence? {
        var core = canonicalize(rawRule)
        if (!core.startsWith("every ")) return null

        var untilDate: LocalDate? = null
        val untilMatch = Regex(" until (\\d{4}-\\d{2}-\\d{2})$").find(core)
        if (untilMatch != null) {
            untilDate = DateHelpers.parseIsoDateOrNull(untilMatch.groupValues[1]) ?: return null
            core = core.removeRange(untilMatch.range).trim()
        }

        val forMatch = Regex(" for (\\d+) times$").find(core)
        if (forMatch != null) {
            val count = forMatch.groupValues[1].toIntOrNull() ?: return null
            if (count !in 1..999) return null
            core = core.removeRange(forMatch.range).trim()
        }

        val afterCompletion = core.endsWith(" after completion")
        if (afterCompletion) {
            core = core.removeSuffix(" after completion").trim()
        }

        val validPattern = when {
            DAY_REGEX.matches(core) -> {
                val n = DAY_REGEX.find(core)?.groupValues?.get(1)?.toIntOrNull() ?: 1
                n in 1..999
            }
            WEEK_REGEX.matches(core) -> {
                val n = WEEK_REGEX.find(core)?.groupValues?.get(1)?.toIntOrNull() ?: 1
                n in 1..999
            }
            WEEKDAY_REGEX.matches(core) -> true
            MONTH_REGEX.matches(core) -> {
                val n = MONTH_REGEX.find(core)?.groupValues?.get(1)?.toIntOrNull() ?: 1
                n in 1..999
            }
            YEAR_REGEX.matches(core) -> {
                val n = YEAR_REGEX.find(core)?.groupValues?.get(1)?.toIntOrNull() ?: 1
                n in 1..999
            }
            NAMED_WEEKDAY_REGEX.matches(core) -> true
            else -> false
        }

        return if (validPattern) {
            ParsedRecurrence(canonicalize(rawRule), afterCompletion, untilDate)
        } else {
            null
        }
    }

    /**
     * Computes the next occurrence ISO date given the current due date (or today) and completion date.
     */
    fun nextOccurrence(
        rule: String,
        currentDueIso: String?,
        completionDate: LocalDate = DateHelpers.today()
    ): String? {
        val parsed = parse(rule) ?: return null
        val base = if (parsed.afterCompletion) {
            completionDate
        } else {
            DateHelpers.parseIsoDateOrNull(currentDueIso) ?: completionDate
        }

        var core = canonicalize(rule)
        core = core.replace(Regex(" until \\d{4}-\\d{2}-\\d{2}$"), "").trim()
        core = core.replace(Regex(" for \\d+ times$"), "").trim()
        core = core.removeSuffix(" after completion").trim()

        val candidate: LocalDate = when {
            DAY_REGEX.matches(core) -> {
                val n = DAY_REGEX.find(core)?.groupValues?.get(1)?.toIntOrNull() ?: 1
                base.plus(DatePeriod(days = n))
            }
            WEEK_REGEX.matches(core) -> {
                val n = WEEK_REGEX.find(core)?.groupValues?.get(1)?.toIntOrNull() ?: 1
                base.plus(DatePeriod(days = 7 * n))
            }
            WEEKDAY_REGEX.matches(core) -> {
                var d = base.plus(DatePeriod(days = 1))
                while (d.dayOfWeek == DayOfWeek.SATURDAY || d.dayOfWeek == DayOfWeek.SUNDAY) {
                    d = d.plus(DatePeriod(days = 1))
                }
                d
            }
            MONTH_REGEX.matches(core) -> {
                val n = MONTH_REGEX.find(core)?.groupValues?.get(1)?.toIntOrNull() ?: 1
                addMonthsClamped(base, n)
            }
            YEAR_REGEX.matches(core) -> {
                val n = YEAR_REGEX.find(core)?.groupValues?.get(1)?.toIntOrNull() ?: 1
                addMonthsClamped(base, n * 12)
            }
            NAMED_WEEKDAY_REGEX.matches(core) -> {
                val intervalMatch = Regex("^every (\\d+) weeks? on ").find(core)
                val weekInterval = intervalMatch?.groupValues?.get(1)?.toIntOrNull() ?: 1
                val daysPart = core.substringAfter(" on ").removePrefix("every ").trim()
                val targetDays = daysPart.split(",")
                    .mapNotNull { DAY_OF_WEEK_MAP[it.trim()] }
                    .toSet()
                findNextWeekday(base, targetDays, weekInterval)
            }
            else -> return null
        }

        val until = parsed.untilDate
        return if (until != null && candidate > until) null else candidate.toString()
    }

    private fun addMonthsClamped(base: LocalDate, monthsToAdd: Int): LocalDate {
        val totalMonths = (base.year * 12 + (base.month.number - 1)) + monthsToAdd
        val targetYear = totalMonths / 12
        val targetMonth = (totalMonths % 12) + 1
        val maxDay = daysInMonth(targetYear, targetMonth)
        return LocalDate(targetYear, targetMonth, minOf(base.day, maxDay))
    }

    private fun findNextWeekday(base: LocalDate, targetDays: Set<DayOfWeek>, weekInterval: Int): LocalDate {
        if (targetDays.isEmpty()) return base.plus(DatePeriod(days = 7 * weekInterval))
        for (offset in 1..7) {
            val candidate = base.plus(DatePeriod(days = offset))
            if (candidate.dayOfWeek in targetDays && weekInterval == 1) {
                return candidate
            }
        }
        // For multi-week intervals, jump (weekInterval - 1) weeks ahead after hitting end of current cycle
        var probe = base.plus(DatePeriod(days = 1))
        while (probe.dayOfWeek !in targetDays) {
            probe = probe.plus(DatePeriod(days = 1))
        }
        return if (probe <= base.plus(DatePeriod(days = 7)) && weekInterval > 1) {
            probe.plus(DatePeriod(days = 7 * (weekInterval - 1)))
        } else {
            probe
        }
    }

    private fun daysInMonth(year: Int, month: Int): Int = when (month) {
        1, 3, 5, 7, 8, 10, 12 -> 31
        4, 6, 9, 11 -> 30
        2 -> if ((year % 4 == 0 && year % 100 != 0) || (year % 400 == 0)) 29 else 28
        else -> 30
    }
}
