package com.redpandaium.doflow.domain.focus

import com.redpandaium.doflow.domain.model.CalendarEventItem
import com.redpandaium.doflow.domain.model.SubtaskItem
import com.redpandaium.doflow.domain.model.TaskItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class WhatToDoNowEngineTest {

    @Test
    fun detectFreeWindow_handlesBeforeEvent_busyUntil_andOpenSchedule() {
        val today = "2026-12-22"
        val events = listOf(
            CalendarEventItem("e1", "u1", "s1", "Team Sync", today, "14:30", today, "15:00", allDay = false),
            CalendarEventItem("e2", "u2", "s1", "Holiday", today, null, today, null, allDay = true)
        )
        // 13:50 -> 40m raw gap before 14:30 -> minus 5m buffer = 35m
        val beforeEv = WhatToDoNowEngine.detectFreeWindow(13 * 60 + 50, today, emptyList(), events)
        assertEquals(FreeWindowSource.BEFORE_EVENT, beforeEv.source)
        assertEquals(35, beforeEv.availableMinutes)
        assertEquals("Team Sync", beforeEv.nextTitle)
        assertEquals("14:30", beforeEv.nextTimeHhMm)

        // 14:40 -> inside meeting until 15:00
        val busy = WhatToDoNowEngine.detectFreeWindow(14 * 60 + 40, today, emptyList(), events)
        assertEquals(FreeWindowSource.BUSY_UNTIL, busy.source)
        assertEquals("15:00", busy.busyUntilHhMm)

        // 16:00 -> open schedule
        val open = WhatToDoNowEngine.detectFreeWindow(16 * 60, today, emptyList(), events)
        assertEquals(FreeWindowSource.OPEN_SCHEDULE, open.source)
        assertEquals(60, open.availableMinutes)
    }

    @Test
    fun recommendTasks_filtersByFit_ranksPriority_andIncludesLongTermDiversitySlot() {
        val today = "2026-12-22"
        val dayMs = 24L * 3_600_000L
        val nowMs = 1_766_397_600_000L

        val tasks = listOf(
            TaskItem(id = "too_long", title = "Deep refactor", priority = 1, dueDate = today, estimateMinutes = 120, createdAt = nowMs, updatedAt = nowMs),
            TaskItem(id = "t1", title = "Overdue invoice", priority = 1, dueDate = "2026-12-20", estimateMinutes = 20, createdAt = nowMs, updatedAt = nowMs),
            TaskItem(id = "t2", title = "Urgent fix", priority = 1, dueDate = today, estimateMinutes = 25, createdAt = nowMs, updatedAt = nowMs),
            TaskItem(id = "t3", title = "Today review", priority = 2, dueDate = today, estimateMinutes = 15, createdAt = nowMs, updatedAt = nowMs),
            TaskItem(id = "t4", title = "My day call", priority = 2, isMyDay = true, estimateMinutes = 15, createdAt = nowMs, updatedAt = nowMs),
            TaskItem(
                id = "t5",
                title = "Almost done report",
                priority = 2,
                dueDate = today,
                estimateMinutes = 20,
                subtasks = listOf(
                    SubtaskItem("s1", "t5", "Draft", isCompleted = true, completedAt = nowMs),
                    SubtaskItem("s2", "t5", "Send")
                ),
                createdAt = nowMs,
                updatedAt = nowMs
            ),
            TaskItem(
                id = "long_term",
                title = "Plan 2027 learning",
                priority = 4,
                dueDate = null,
                estimateMinutes = 30,
                createdAt = nowMs - 20 * dayMs,
                updatedAt = nowMs - 20 * dayMs
            )
        )

        val recs = WhatToDoNowEngine.recommendTasks(
            availableMinutes = 45,
            todayIso = today,
            nowEpochMillis = nowMs,
            openTasks = tasks,
            limit = 5
        )
        assertEquals(5, recs.size)
        assertTrue(recs.none { it.task.id == "too_long" })
        assertEquals("t1", recs.first().task.id)
        assertTrue(recs.any { it.task.id == "long_term" }, "Expected a diversity slot for the neglected long-term task")

        // Edge case: zero/negative window returns empty list
        assertTrue(WhatToDoNowEngine.recommendTasks(0, today, nowMs, tasks).isEmpty())
    }
}
