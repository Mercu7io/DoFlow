package com.redpandaium.doflow.domain.parser

import com.redpandaium.doflow.util.DateHelpers
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus

data class QuickAddParseResult(
    val title: String,
    val dueDate: String? = null,
    val dueTime: String? = null,
    val priority: Int? = null,
    val isImportant: Boolean = false,
    val labelNames: List<String> = emptyList()
)

data class DetectedDateSuggestion(
    val dateIso: String,
    val timeHhMm: String? = null,
    val matchedText: String,
    val cleanedTitle: String
)

object QuickAddParser {
    private val PRIORITY_TOKEN_REGEX = Regex("^!([1-4]|urgent|high|medium|normal|important)$", RegexOption.IGNORE_CASE)
    private val LABEL_TOKEN_REGEX = Regex("^#([\\p{L}0-9_-]{1,50})$")
    private val ISO_DATE_REGEX = Regex("^\\d{4}-\\d{2}-\\d{2}$")
    private val SLASH_DATE_REGEX = Regex("^(\\d{1,2})/(\\d{1,2})(?:/(\\d{2,4}))?$")
    private val TIME_24H_REGEX = Regex("^(\\d{1,2})[:h](\\d{2})?$", RegexOption.IGNORE_CASE)
    private val TIME_AMPM_REGEX = Regex("^(\\d{1,2})(?::(\\d{2}))?(am|pm)$", RegexOption.IGNORE_CASE)

    private val TODAY_KEYWORDS = setOf("today", "aujourd'hui", "aujourdhui", "hoy", "heute", "oggi", "hoje")
    private val TOMORROW_KEYWORDS = setOf("tomorrow", "demain", "mañana", "manana", "morgen", "domani", "amanhã", "amanha")
    private val AFTER_TOMORROW_PHRASES = listOf("après-demain", "apres-demain", "day after tomorrow", "pasado mañana")

    private val WEEKDAY_KEYWORDS: Map<String, DayOfWeek> = mapOf(
        "monday" to DayOfWeek.MONDAY, "lundi" to DayOfWeek.MONDAY, "lunes" to DayOfWeek.MONDAY, "montag" to DayOfWeek.MONDAY, "lunedi" to DayOfWeek.MONDAY, "segunda" to DayOfWeek.MONDAY,
        "tuesday" to DayOfWeek.TUESDAY, "mardi" to DayOfWeek.TUESDAY, "martes" to DayOfWeek.TUESDAY, "dienstag" to DayOfWeek.TUESDAY, "martedi" to DayOfWeek.TUESDAY, "terca" to DayOfWeek.TUESDAY,
        "wednesday" to DayOfWeek.WEDNESDAY, "mercredi" to DayOfWeek.WEDNESDAY, "miercoles" to DayOfWeek.WEDNESDAY, "miércoles" to DayOfWeek.WEDNESDAY, "mittwoch" to DayOfWeek.WEDNESDAY, "mercoledi" to DayOfWeek.WEDNESDAY, "quarta" to DayOfWeek.WEDNESDAY,
        "thursday" to DayOfWeek.THURSDAY, "jeudi" to DayOfWeek.THURSDAY, "jueves" to DayOfWeek.THURSDAY, "donnerstag" to DayOfWeek.THURSDAY, "giovedi" to DayOfWeek.THURSDAY, "quinta" to DayOfWeek.THURSDAY,
        "friday" to DayOfWeek.FRIDAY, "vendredi" to DayOfWeek.FRIDAY, "viernes" to DayOfWeek.FRIDAY, "freitag" to DayOfWeek.FRIDAY, "venerdi" to DayOfWeek.FRIDAY, "sexta" to DayOfWeek.FRIDAY,
        "saturday" to DayOfWeek.SATURDAY, "samedi" to DayOfWeek.SATURDAY, "sabado" to DayOfWeek.SATURDAY, "sábado" to DayOfWeek.SATURDAY, "samstag" to DayOfWeek.SATURDAY, "sabato" to DayOfWeek.SATURDAY,
        "sunday" to DayOfWeek.SUNDAY, "dimanche" to DayOfWeek.SUNDAY, "domingo" to DayOfWeek.SUNDAY, "sonntag" to DayOfWeek.SUNDAY, "domenica" to DayOfWeek.SUNDAY
    )

    fun parse(rawInput: String, today: LocalDate = DateHelpers.today()): QuickAddParseResult {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) {
            return QuickAddParseResult(title = "")
        }

        val tokens = trimmed.split(Regex("\\s+"))
        val keptTokens = mutableListOf<String>()
        var dueDate: String? = null
        var dueTime: String? = null
        var priority: Int? = null
        var isImportant = false
        val labels = linkedSetOf<String>()

        for (token in tokens) {
            val lower = token.lowercase()
            when {
                lower == "today" && dueDate == null -> {
                    dueDate = today.toString()
                }
                lower == "tomorrow" && dueDate == null -> {
                    dueDate = today.plus(1, DateTimeUnit.DAY).toString()
                }
                ISO_DATE_REGEX.matches(token) && dueDate == null -> {
                    val parsedDate = DateHelpers.parseIsoDateOrNull(token)
                    if (parsedDate != null) {
                        dueDate = parsedDate.toString()
                    } else {
                        keptTokens += token
                    }
                }
                token == "*" -> {
                    isImportant = true
                }
                PRIORITY_TOKEN_REGEX.matches(token) -> {
                    when (PRIORITY_TOKEN_REGEX.matchEntire(token)!!.groupValues[1].lowercase()) {
                        "1", "urgent" -> {
                            priority = 1
                            isImportant = true
                        }
                        "2", "high" -> priority = 2
                        "3", "medium" -> priority = 3
                        "4", "normal" -> priority = 4
                        "important" -> isImportant = true
                    }
                }
                LABEL_TOKEN_REGEX.matches(token) -> {
                    val labelName = LABEL_TOKEN_REGEX.matchEntire(token)!!.groupValues[1]
                    labels += labelName
                }
                else -> keptTokens += token
            }
        }

        val cleanTitle = keptTokens.joinToString(" ").trim().ifEmpty { trimmed }
        return QuickAddParseResult(
            title = cleanTitle,
            dueDate = dueDate,
            dueTime = dueTime,
            priority = priority,
            isImportant = isImportant,
            labelNames = labels.toList()
        )
    }

    /**
     * Detects natural-language date & time hints inside draft task titles across supported languages
     * without stripping anything automatically until the user clicks "Apply".
     */
    fun detectDateSuggestion(
        rawInput: String,
        today: LocalDate = DateHelpers.today()
    ): DetectedDateSuggestion? {
        val trimmed = rawInput.trim()
        if (trimmed.length < 3) return null
        val lowerFull = trimmed.lowercase()

        var matchedDate: LocalDate? = null
        val matchedParts = mutableListOf<String>()
        var workingTitle = trimmed

        for (phrase in AFTER_TOMORROW_PHRASES) {
            val idx = lowerFull.indexOf(phrase)
            if (idx >= 0) {
                matchedDate = today.plus(2, DateTimeUnit.DAY)
                val slice = trimmed.substring(idx, idx + phrase.length)
                matchedParts += slice
                workingTitle = workingTitle.removeRange(idx, idx + phrase.length).replace(Regex("\\s+"), " ").trim()
                break
            }
        }

        val tokens = workingTitle.split(Regex("\\s+"))
        val kept = mutableListOf<String>()
        var detectedTime: String? = null

        for (token in tokens) {
            val cleanLower = token.trim(',', ';', '.', '!', '?').lowercase()
            if (matchedDate == null) {
                val isoCandidate = DateHelpers.parseIsoDateOrNull(cleanLower)
                val weekdayCandidate = WEEKDAY_KEYWORDS[cleanLower]
                val slashDate = parseSlashDate(cleanLower, today)
                when {
                    cleanLower in TODAY_KEYWORDS -> {
                        matchedDate = today
                        matchedParts += token
                        continue
                    }
                    cleanLower in TOMORROW_KEYWORDS -> {
                        matchedDate = today.plus(1, DateTimeUnit.DAY)
                        matchedParts += token
                        continue
                    }
                    weekdayCandidate != null -> {
                        matchedDate = nextWeekday(today, weekdayCandidate)
                        matchedParts += token
                        continue
                    }
                    isoCandidate != null -> {
                        matchedDate = isoCandidate
                        matchedParts += token
                        continue
                    }
                    slashDate != null -> {
                        matchedDate = slashDate
                        matchedParts += token
                        continue
                    }
                }
            }
            if (detectedTime == null) {
                val timeCandidate = parseTimeToken(cleanLower)
                if (timeCandidate != null) {
                    detectedTime = timeCandidate
                    matchedParts += token
                    continue
                }
            }
            kept += token
        }

        val finalDate = matchedDate ?: return null
        val cleaned = kept.joinToString(" ").replace(Regex("\\s+"), " ").trim()
        return DetectedDateSuggestion(
            dateIso = finalDate.toString(),
            timeHhMm = detectedTime,
            matchedText = matchedParts.joinToString(" "),
            cleanedTitle = cleaned.ifEmpty { trimmed }
        )
    }

    private fun parseSlashDate(token: String, today: LocalDate): LocalDate? {
        val m = SLASH_DATE_REGEX.matchEntire(token) ?: return null
        val day = m.groupValues[1].toIntOrNull() ?: return null
        val month = m.groupValues[2].toIntOrNull() ?: return null
        val yearRaw = m.groupValues[3].toIntOrNull()
        val year = when {
            yearRaw == null -> today.year
            yearRaw < 100 -> 2000 + yearRaw
            else -> yearRaw
        }
        val candidate = runCatching { LocalDate(year, month, day) }.getOrNull() ?: return null
        return if (yearRaw == null && candidate < today) {
            runCatching { LocalDate(year + 1, month, day) }.getOrNull() ?: candidate
        } else {
            candidate
        }
    }

    private fun nextWeekday(today: LocalDate, target: DayOfWeek): LocalDate {
        for (offset in 1..7) {
            val d = today.plus(offset, DateTimeUnit.DAY)
            if (d.dayOfWeek == target) return d
        }
        return today.plus(7, DateTimeUnit.DAY)
    }

    private fun parseTimeToken(token: String): String? {
        TIME_AMPM_REGEX.matchEntire(token)?.let { m ->
            var h = m.groupValues[1].toIntOrNull() ?: return null
            val min = m.groupValues[2].toIntOrNull() ?: 0
            val ampm = m.groupValues[3].lowercase()
            if (h !in 1..12 || min !in 0..59) return null
            if (ampm == "pm" && h < 12) h += 12
            if (ampm == "am" && h == 12) h = 0
            return "${h.toString().padStart(2, '0')}:${min.toString().padStart(2, '0')}"
        }
        TIME_24H_REGEX.matchEntire(token)?.let { m ->
            // Require ':' or 'h' explicitly present cleanly so plain numbers like "2026" aren't treated as times
            if (!token.contains(':') && !token.contains('h', ignoreCase = true)) return null
            val h = m.groupValues[1].toIntOrNull() ?: return null
            val min = if (m.groupValues[2].isEmpty()) 0 else m.groupValues[2].toIntOrNull() ?: return null
            if (h !in 0..23 || min !in 0..59) return null
            return "${h.toString().padStart(2, '0')}:${min.toString().padStart(2, '0')}"
        }
        return null
    }
}
