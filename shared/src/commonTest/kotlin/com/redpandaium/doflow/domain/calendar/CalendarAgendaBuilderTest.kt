package com.redpandaium.doflow.domain.calendar

import com.redpandaium.doflow.domain.model.CalendarEventItem
import com.redpandaium.doflow.domain.model.TaskItem
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CalendarAgendaBuilderTest {

    @Test
    fun buildDayEntries_placesUntimedTasksFirstAndInterleavesTimedEntriesChronologically() {
        val dateIso = "2026-12-12"
        val tasks = listOf(
            TaskItem(id = "t_timed", title = "Dentist", dueDate = dateIso, dueTime = "11:00", createdAt = 1L, updatedAt = 1L),
            TaskItem(id = "t_untimed", title = "Pay bill", dueDate = dateIso, dueTime = null, priority = 2, createdAt = 2L, updatedAt = 2L),
            TaskItem(id = "t_early", title = "Coffee prep", dueDate = dateIso, dueTime = "8:30", priority = 3, createdAt = 3L, updatedAt = 3L),
            TaskItem(id = "t_blank_time", title = "Call Sam", dueDate = dateIso, dueTime = "   ", priority = 1, createdAt = 4L, updatedAt = 4L)
        )
        val events = listOf(
            CalendarEventItem(id = "e1", uid = "u1", subscriptionId = "s1", summary = "Morning Standup", startDate = dateIso, startTime = "10:30", allDay = false),
            CalendarEventItem(id = "e2", uid = "u2", subscriptionId = "s1", summary = "All day Holiday", startDate = dateIso, startTime = null, allDay = true),
            CalendarEventItem(id = "e3", uid = "u3", subscriptionId = "s1", summary = "Lunch Jasmine", startDate = dateIso, startTime = "13:30", allDay = false)
        )

        val ordered = CalendarAgendaBuilder.buildDayEntries(dateIso, tasks, events)
        val orderedIds = ordered.map {
            when (it) {
                is CalendarAgendaEntry.TaskEntry -> it.task.id
                is CalendarAgendaEntry.EventEntry -> it.event.id
            }
        }

        // Untimed tasks (ordered by priority p1 -> p2), then untimed/all-day event, then timed chronological (08:30, 10:30, 11:00, 13:30)
        assertEquals(
            listOf("t_blank_time", "t_untimed", "e2", "t_early", "e1", "t_timed", "e3"),
            orderedIds
        )
    }

    @Test
    fun buildTimelineDays_skipsEmptyDaysAndHasNoFifteenDayLimit() {
        val anchor = LocalDate(2026, 12, 12)
        val jan = LocalDate(2027, 1, 15)
        val farFuture = LocalDate(2028, 6, 20)
        val tasks = listOf(
            TaskItem(id = "t_far", title = "Long-range Goal", dueDate = farFuture.toString(), createdAt = 3L, updatedAt = 3L),
            TaskItem(id = "t_anchor", title = "Start Sprint", dueDate = anchor.toString(), createdAt = 1L, updatedAt = 1L),
            TaskItem(id = "t_jan", title = "New Year Review", dueDate = jan.toString(), createdAt = 2L, updatedAt = 2L)
        )
        val timeline = CalendarAgendaBuilder.buildTimelineDays(tasks, emptyList())
        assertEquals(listOf(anchor, jan, farFuture), timeline.map { it.date })
        assertTrue(timeline.all { it.entries.isNotEmpty() })

        // Selecting an empty date jumps straight to the next date with a task/event
        assertEquals(jan, CalendarAgendaBuilder.resolveTargetDayForSelection(LocalDate(2026, 12, 13), timeline))
        assertEquals(farFuture, CalendarAgendaBuilder.resolveTargetDayForSelection(LocalDate(2027, 2, 1), timeline))
        // After all active days falls back to the last available active day
        assertEquals(farFuture, CalendarAgendaBuilder.resolveTargetDayForSelection(LocalDate(2030, 1, 1), timeline))
        // Empty agenda yields null
        assertNull(CalendarAgendaBuilder.resolveTargetDayForSelection(anchor, emptyList()))
        assertNull(CalendarAgendaBuilder.normalizeTime("not-a-time"))
    }
}
