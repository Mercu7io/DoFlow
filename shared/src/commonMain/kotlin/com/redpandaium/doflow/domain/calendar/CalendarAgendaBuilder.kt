package com.redpandaium.doflow.domain.calendar

import com.redpandaium.doflow.domain.model.CalendarEventItem
import com.redpandaium.doflow.domain.model.TaskItem
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus

sealed interface CalendarAgendaEntry {
    data class TaskEntry(val task: TaskItem) : CalendarAgendaEntry
    data class EventEntry(val event: CalendarEventItem) : CalendarAgendaEntry
}

data class CalendarDayAgenda(
    val date: LocalDate,
    val entries: List<CalendarAgendaEntry>
)

/**
 * Pure domain builder for Calendar agenda sorting and continuous multi-day scrolling.
 *
 * Ordering rule per day:
 * 1. Tasks without a specific time (dueTime blank/null), open before completed.
 * 2. All-day calendar events without a specific startTime.
 * 3. Timed tasks and timed calendar events interleaved strictly by chronological HH:mm order.
 */
object CalendarAgendaBuilder {

    fun buildDayEntries(
        dateIso: String,
        tasks: List<TaskItem>,
        events: List<CalendarEventItem>
    ): List<CalendarAgendaEntry> {
        val dayTasks = tasks.filter {
            it.dueDate == dateIso || (it.dueDate == null && it.startDate == dateIso)
        }
        val dayEvents = events.filter { ev ->
            val end = ev.endDate ?: ev.startDate
            dateIso >= ev.startDate && dateIso <= end
        }

        val untimedTasks = dayTasks
            .filter { normalizeTime(it.dueTime) == null }
            .sortedWith(compareBy<TaskItem> { it.isCompleted }.thenBy { it.priority }.thenBy { it.position })
            .map { CalendarAgendaEntry.TaskEntry(it) }

        val untimedEvents = dayEvents
            .filter { it.allDay || normalizeTime(it.startTime) == null }
            .sortedBy { it.summary.lowercase() }
            .map { CalendarAgendaEntry.EventEntry(it) }

        val timedCombined: List<Pair<String, Pair<Int, CalendarAgendaEntry>>> = buildList {
            dayTasks.forEach { t ->
                val tm = normalizeTime(t.dueTime) ?: return@forEach
                add(tm to (0 to CalendarAgendaEntry.TaskEntry(t)))
            }
            dayEvents.forEach { ev ->
                if (!ev.allDay) {
                    val tm = normalizeTime(ev.startTime) ?: return@forEach
                    add(tm to (1 to CalendarAgendaEntry.EventEntry(ev)))
                }
            }
        }.sortedWith(
            compareBy<Pair<String, Pair<Int, CalendarAgendaEntry>>> { it.first }
                .thenBy { it.second.first }
        )

        return untimedTasks + untimedEvents + timedCombined.map { it.second.second }
    }

    fun buildTimelineDays(
        anchorDate: LocalDate,
        today: LocalDate,
        tasks: List<TaskItem>,
        events: List<CalendarEventItem>,
        pastActiveDays: Int = 60,
        futureActiveDays: Int = 180
    ): List<CalendarDayAgenda> {
        val minBound = today.plus(DatePeriod(days = -pastActiveDays))
        val maxBound = today.plus(DatePeriod(days = futureActiveDays))
        val dateSet = linkedSetOf<LocalDate>()

        // Continuous nearby day window around anchorDate and today so scrolling smoothly steps day-by-day
        for (offset in -7..14) {
            dateSet += anchorDate.plus(DatePeriod(days = offset))
        }
        dateSet += today
        dateSet += anchorDate

        // Plus all active days with tasks or events within bounds
        tasks.forEach { t ->
            val iso = t.dueDate ?: t.startDate ?: return@forEach
            val parsed = runCatching { LocalDate.parse(iso) }.getOrNull() ?: return@forEach
            if (parsed in minBound..maxBound) dateSet += parsed
        }
        events.forEach { ev ->
            val parsed = runCatching { LocalDate.parse(ev.startDate) }.getOrNull() ?: return@forEach
            if (parsed in minBound..maxBound) dateSet += parsed
        }

        return dateSet
            .toSortedSet()
            .map { day ->
                CalendarDayAgenda(
                    date = day,
                    entries = buildDayEntries(day.toString(), tasks, events)
                )
            }
    }

    internal fun normalizeTime(raw: String?): String? {
        val cleaned = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val match = TIME_REGEX.find(cleaned) ?: return null
        val h = match.groupValues[1].toIntOrNull()?.takeIf { it in 0..23 } ?: return null
        val m = match.groupValues[2].toIntOrNull()?.takeIf { it in 0..59 } ?: return null
        return "${h.toString().padStart(2, '0')}:${m.toString().padStart(2, '0')}"
    }

    private val TIME_REGEX = Regex("(\\d{1,2}):(\\d{2})")
}
