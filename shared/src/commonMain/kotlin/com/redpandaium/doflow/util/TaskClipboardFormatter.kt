package com.redpandaium.doflow.util

import com.redpandaium.doflow.domain.model.TaskItem

object TaskClipboardFormatter {
    fun format(task: TaskItem, includeSteps: Boolean): String {
        if (!includeSteps || task.subtasks.isEmpty()) return task.title
        return buildString {
            append(task.title)
            task.subtasks.forEach { sub ->
                append('\n')
                append(if (sub.isCompleted) "- [x] " else "- [ ] ")
                append(sub.title)
            }
        }
    }
}
