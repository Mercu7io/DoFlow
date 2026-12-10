package com.redpandaium.doflow.domain.parser

import com.redpandaium.doflow.util.DateHelpers
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus

data class QuickAddParseResult(
    val title: String,
    val dueDate: String? = null,
    val priority: Int? = null,
    val isImportant: Boolean = false,
    val labelNames: List<String> = emptyList()
)

object QuickAddParser {
    private val PRIORITY_TOKEN_REGEX = Regex("^!([1-4]|urgent|high|medium|normal|important)$", RegexOption.IGNORE_CASE)
    private val LABEL_TOKEN_REGEX = Regex("^#([\\p{L}0-9_-]{1,50})$")
    private val ISO_DATE_REGEX = Regex("^\\d{4}-\\d{2}-\\d{2}$")

    fun parse(rawInput: String, today: LocalDate = DateHelpers.today()): QuickAddParseResult {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) {
            return QuickAddParseResult(title = "")
        }

        val tokens = trimmed.split(Regex("\\s+"))
        val keptTokens = mutableListOf<String>()
        var dueDate: String? = null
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
            priority = priority,
            isImportant = isImportant,
            labelNames = labels.toList()
        )
    }
}
