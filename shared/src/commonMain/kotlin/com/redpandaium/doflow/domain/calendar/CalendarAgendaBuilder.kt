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
) {
    val dateIso: String get() = date.toString()
}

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

    /**
     * Builds the continuous chronological agenda containing ONLY days that actually have
     * at least one task or calendar event across any date range (no 15-day/horizon cap).
     */
    fun buildTimelineDays(
        tasks: List<TaskItem>,
        events: List<CalendarEventItem>
    ): List<CalendarDayAgenda> {
        val dateSet = linkedSetOf<LocalDate>()

        tasks.forEach { t ->
            val iso = t.dueDate ?: t.startDate ?: return@forEach
            val parsed = runCatching { LocalDate.parse(iso) }.getOrNull() ?: return@forEach
            dateSet += parsed
        }
        events.forEach { ev ->
            val start = runCatching { LocalDate.parse(ev.startDate) }.getOrNull() ?: return@forEach
            val end = ev.endDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: start
            var cur = start
            var steps = 0
            while (cur <= end && steps < MAX_MULTIDAY_SPAN) {
                dateSet += cur
                cur = cur.plus(DatePeriod(days = 1))
                steps++
            }
        }

        return dateSet
            .toSortedSet()
            .mapNotNull { day ->
                val entries = buildDayEntries(day.toString(), tasks, events)
                if (entries.isEmpty()) null else CalendarDayAgenda(date = day, entries = entries)
            }
    }

    /**
     * When the user selects an empty date with no tasks/events, jumps straight to the next
     * upcoming date that has a task/event (or the last available active date if after all items).
     */
    fun resolveTargetDayForSelection(
        tappedDate: LocalDate,
        nonEmptyDays: List<CalendarDayAgenda>
    ): LocalDate? {
        if (nonEmptyDays.isEmpty()) return null
        return nonEmptyDays.firstOrNull { it.date >= tappedDate }?.date
            ?: nonEmptyDays.lastOrNull()?.date
    }

    internal fun normalizeTime(raw: String?): String? {
        val cleaned = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val match = TIME_REGEX.find(cleaned) ?: return null
        val h = match.groupValues[1].toIntOrNull()?.takeIf { it in 0..23 } ?: return null
        val m = match.groupValues[2].toIntOrNull()?.takeIf { it in 0..59 } ?: return null
        return "${h.toString().padStart(2, '0')}:${m.toString().padStart(2, '0')}"
    }

    private const val MAX_MULTIDAY_SPAN = 31
    private val TIME_REGEX = Regex("(\\d{1,2}):(\\d{2})")
}
