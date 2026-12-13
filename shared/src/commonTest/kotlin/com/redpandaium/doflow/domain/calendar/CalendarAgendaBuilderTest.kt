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
    fun buildTimelineDays_coversNearbyWindowAndActiveOutOfRangeDays() {
        val anchor = LocalDate(2026, 12, 12)
        val today = LocalDate(2026, 12, 13)
        val tasks = listOf(
            TaskItem(id = "t_jan", title = "New Year Review", dueDate = "2027-01-15", createdAt = 1L, updatedAt = 1L)
        )
        val timeline = CalendarAgendaBuilder.buildTimelineDays(anchor, today, tasks, emptyList())
        assertTrue(timeline.any { it.date == anchor })
        assertTrue(timeline.any { it.date == today })
        assertTrue(timeline.any { it.date == LocalDate(2027, 1, 15) })
        assertEquals(timeline.map { it.date }, timeline.map { it.date }.sorted())
        assertNull(CalendarAgendaBuilder.normalizeTime("not-a-time"))
    }
}
