package com.redpandaium.doflow.util

import com.redpandaium.doflow.domain.model.SubtaskItem
import com.redpandaium.doflow.domain.model.TaskItem
import kotlin.test.Test
import kotlin.test.assertEquals

class TaskClipboardFormatterTest {

    @Test
    fun format_outputsTitleOnlyOrMarkdownChecklistWithSteps() {
        val task = TaskItem(
            id = "t1",
            title = "Pack for trip",
            subtasks = listOf(
                SubtaskItem("s1", "t1", "Passport", isCompleted = true, completedAt = 100L),
                SubtaskItem("s2", "t1", "Charger")
            )
        )
        assertEquals("Pack for trip", TaskClipboardFormatter.format(task, includeSteps = false))
        assertEquals(
            "Pack for trip\n- [x] Passport\n- [ ] Charger",
            TaskClipboardFormatter.format(task, includeSteps = true)
        )
    }

    @Test
    fun format_handlesTaskWithoutStepsGracefully() {
        val emptySteps = TaskItem(id = "t2", title = "Call Alex")
        assertEquals("Call Alex", TaskClipboardFormatter.format(emptySteps, includeSteps = true))
    }
}
