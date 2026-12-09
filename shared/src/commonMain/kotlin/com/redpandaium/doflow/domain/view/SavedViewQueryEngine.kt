package com.redpandaium.doflow.domain.view

import com.redpandaium.doflow.domain.model.SavedViewItem
import com.redpandaium.doflow.domain.model.TaskItem
import com.redpandaium.doflow.util.DateHelpers

/**
 * Evaluates OpenTodo Saved View filter queries locally against offline SQLDelight tasks.
 * Supported tokens (whitespace-separated, case-insensitive, supports `-` negation):
 * - `due:today`, `due:overdue`, `due:upcoming`, `due:none`, `due:any`, `due:YYYY-MM-DD`
 * - `priority:1`..`priority:4`, `p1`..`p4`, `urgent`, `important`
 * - `@label` / `#label` / `label:<name>`
 * - `project:<name-or-id>`
 * - `completed`, `open`, `has:due`, `has:notes`, `assigned:me`
 * - Free-text substring terms matching title, description, labels, or steps
 */
object SavedViewQueryEngine {

    fun filterTasks(
        tasks: List<TaskItem>,
        view: SavedViewItem,
        currentUserId: String?,
        todayIso: String = DateHelpers.todayIso()
    ): List<TaskItem> {
        val tokens = tokenize(view.query)
        return tasks.filter { task ->
            if (!view.showCompleted && task.isCompleted) return@filter false
            tokens.all { token -> matchesToken(task, token, currentUserId, todayIso) }
        }
    }

    private fun tokenize(query: String): List<String> {
        if (query.isBlank()) return emptyList()
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        for (ch in query.trim()) {
            when {
                ch == '"' -> inQuotes = !inQuotes
                ch.isWhitespace() && !inQuotes -> {
                    if (current.isNotEmpty()) {
                        result += current.toString()
                        current.clear()
                    }
                }
                else -> current.append(ch)
            }
        }
        if (current.isNotEmpty()) result += current.toString()
        return result
    }

    private fun matchesToken(
        task: TaskItem,
        rawToken: String,
        currentUserId: String?,
        todayIso: String
    ): Boolean {
        val negated = rawToken.startsWith("-") && rawToken.length > 1
        val token = (if (negated) rawToken.substring(1) else rawToken).lowercase()
        val matched = when {
            token == "important" || token == "starred" -> task.isImportant || task.priority <= 2
            token == "urgent" -> task.priority == 1
            token == "p1" || token == "priority:1" || token == "priority:urgent" -> task.priority == 1
            token == "p2" || token == "priority:2" || token == "priority:high" -> task.priority == 2
            token == "p3" || token == "priority:3" || token == "priority:medium" -> task.priority == 3
            token == "p4" || token == "priority:4" || token == "priority:normal" -> task.priority == 4
            token == "completed" || token == "done" -> task.isCompleted
            token == "open" || token == "active" -> !task.isCompleted
            token == "has:notes" -> task.description.isNotBlank()
            token == "has:due" || token == "due:any" -> !task.dueDate.isNullOrBlank()
            token == "due:none" || token == "no:due" -> task.dueDate.isNullOrBlank()
            token == "due:today" || token == "today" -> task.dueDate == todayIso
            token == "due:overdue" || token == "overdue" -> !task.dueDate.isNullOrBlank() && task.dueDate < todayIso && !task.isCompleted
            token == "due:upcoming" || token == "upcoming" -> !task.dueDate.isNullOrBlank() && task.dueDate >= todayIso
            token.startsWith("due:") -> task.dueDate == token.removePrefix("due:")
            token == "assigned:me" -> currentUserId != null && task.assigneeId == currentUserId
            token.startsWith("@") || token.startsWith("#") -> {
                val target = token.drop(1)
                task.labels.any { it.name.lowercase() == target || it.name.lowercase().contains(target) }
            }
            token.startsWith("label:") -> {
                val target = token.removePrefix("label:")
                task.labels.any { it.name.lowercase() == target || it.name.lowercase().contains(target) }
            }
            token.startsWith("project:") -> {
                val target = token.removePrefix("project:")
                task.projectId?.lowercase() == target || task.projectName?.lowercase()?.contains(target) == true
            }
            else -> {
                task.title.lowercase().contains(token) ||
                    task.description.lowercase().contains(token) ||
                    task.labels.any { it.name.lowercase().contains(token) } ||
                    task.subtasks.any { it.title.lowercase().contains(token) }
            }
        }
        return if (negated) !matched else matched
    }
}
