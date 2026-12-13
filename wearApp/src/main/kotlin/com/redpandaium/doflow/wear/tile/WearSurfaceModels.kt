package com.redpandaium.doflow.wear.tile

import com.redpandaium.doflow.domain.model.TaskItem

data class WearTileSnapshot(
    val headerLabel: String,
    val tasks: List<TaskItem>,
    val totalOpen: Int
)

data class WearComplicationSummary(
    val openCount: Int,
    val doneCount: Int,
    val totalCount: Int
)

object WearSurfaceMapper {
    const val ACTION_TOGGLE_PREFIX = "toggle:"
    private const val MAX_TILE_TASKS = 3

    fun buildTileSnapshot(
        myDayTasks: List<TaskItem>,
        inboxFallbackTasks: List<TaskItem>
    ): WearTileSnapshot {
        val openMyDay = myDayTasks.filter { !it.isCompleted }
        val useMyDay = openMyDay.isNotEmpty() || myDayTasks.isNotEmpty()
        val sourceOpen = if (useMyDay) openMyDay else inboxFallbackTasks.filter { !it.isCompleted }
        val header = if (useMyDay) "DoFlow • My Day" else "DoFlow • Inbox"
        return WearTileSnapshot(
            headerLabel = header,
            tasks = sourceOpen.take(MAX_TILE_TASKS),
            totalOpen = sourceOpen.size
        )
    }

    fun buildComplicationSummary(myDayTasks: List<TaskItem>): WearComplicationSummary {
        val open = myDayTasks.count { !it.isCompleted }
        val done = myDayTasks.count { it.isCompleted }
        return WearComplicationSummary(
            openCount = open,
            doneCount = done,
            totalCount = myDayTasks.size
        )
    }

    fun parseToggleTaskId(clickableId: String): String? =
        clickableId.takeIf { it.startsWith(ACTION_TOGGLE_PREFIX) }
            ?.removePrefix(ACTION_TOGGLE_PREFIX)
            ?.takeIf { it.isNotBlank() }

    fun computeWearVersionCode(baseVersionCode: Int, offset: Int = 1_000_000): Int =
        baseVersionCode.coerceAtLeast(1) + offset
}
