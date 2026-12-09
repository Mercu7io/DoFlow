package com.redpandaium.doflow.domain.view

import com.redpandaium.doflow.domain.model.LabelItem
import com.redpandaium.doflow.domain.model.SavedViewItem
import com.redpandaium.doflow.domain.model.TaskItem
import kotlin.test.Test
import kotlin.test.assertEquals

class SavedViewQueryEngineTest {

    private val tasks = listOf(
        TaskItem(
            id = "t1",
            title = "Pay hotel deposit",
            priority = 1,
            isImportant = true,
            dueDate = "2026-12-09",
            labels = listOf(LabelItem("l1", "Travel"))
        ),
        TaskItem(
            id = "t2",
            title = "Grocery run",
            priority = 4,
            dueDate = "2026-12-07",
            labels = listOf(LabelItem("l2", "Home"))
        ),
        TaskItem(
            id = "t3",
            title = "Finish audit report",
            priority = 2,
            completedAt = 100L,
            dueDate = "2026-12-09"
        )
    )

    @Test
    fun savedViewQuery_filtersByPriorityDueDateLabelAndNegation() {
        val view = SavedViewItem(
            id = "v1",
            name = "Urgent Travel",
            query = "due:today priority:1 @Travel",
            showCompleted = false
        )
        val matched = SavedViewQueryEngine.filterTasks(tasks, view, currentUserId = null, todayIso = "2026-12-09")
        assertEquals(listOf("t1"), matched.map { it.id })

        val overdueView = SavedViewItem(
            id = "v2",
            name = "Overdue excluding Travel",
            query = "due:overdue -@Travel",
            showCompleted = false
        )
        val overdue = SavedViewQueryEngine.filterTasks(tasks, overdueView, currentUserId = null, todayIso = "2026-12-09")
        assertEquals(listOf("t2"), overdue.map { it.id })
    }

    @Test
    fun savedViewQuery_handlesShowCompletedAndQuotedFreeText() {
        val view = SavedViewItem(
            id = "v3",
            name = "Audit Search",
            query = "\"audit report\"",
            showCompleted = true
        )
        val matched = SavedViewQueryEngine.filterTasks(tasks, view, currentUserId = null, todayIso = "2026-12-09")
        assertEquals(listOf("t3"), matched.map { it.id })

        val hiddenCompleted = view.copy(showCompleted = false)
        assertEquals(emptyList(), SavedViewQueryEngine.filterTasks(tasks, hiddenCompleted, null, "2026-12-09"))
    }
}
