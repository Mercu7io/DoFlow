package com.redpandaium.doflow.wear

import com.redpandaium.doflow.domain.model.TaskItem
import com.redpandaium.doflow.wear.tile.WearSurfaceMapper
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class WearSurfaceMapperTest {

    private fun sampleTask(id: String, title: String, completed: Boolean = false) = TaskItem(
        id = id,
        title = title,
        completedAt = if (completed) 150L else null,
        createdAt = 100L,
        updatedAt = 100L
    )

    @Test
    fun buildTileSnapshot_capsAtThreeAndFallsBackToInboxWhenMyDayEmpty() {
        val myDay = listOf(
            sampleTask("1", "Completed", completed = true),
            sampleTask("2", "Dentist 14:30"),
            sampleTask("3", "Buy milk"),
            sampleTask("4", "Ship v1.0.4"),
            sampleTask("5", "Extra hidden")
        )
        val snap = WearSurfaceMapper.buildTileSnapshot(myDay, emptyList())
        assertEquals("DoFlow • My Day", snap.headerLabel)
        assertEquals(4, snap.totalOpen)
        assertEquals(listOf("2", "3", "4"), snap.tasks.map { it.id })

        val inbox = listOf(sampleTask("in1", "Triage inbox"))
        val fallbackSnap = WearSurfaceMapper.buildTileSnapshot(emptyList(), inbox)
        assertEquals("DoFlow • Inbox", fallbackSnap.headerLabel)
        assertEquals(listOf("in1"), fallbackSnap.tasks.map { it.id })
    }

    @Test
    fun complicationSummaryToggleParserAndVersionOffset_workCorrectly() {
        val tasks = listOf(
            sampleTask("a", "Open 1", completed = false),
            sampleTask("b", "Done 1", completed = true),
            sampleTask("c", "Open 2", completed = false)
        )
        val summary = WearSurfaceMapper.buildComplicationSummary(tasks)
        assertEquals(2, summary.openCount)
        assertEquals(1, summary.doneCount)
        assertEquals(3, summary.totalCount)

        assertEquals("task_99", WearSurfaceMapper.parseToggleTaskId("toggle:task_99"))
        assertNull(WearSurfaceMapper.parseToggleTaskId("toggle:"))
        assertNull(WearSurfaceMapper.parseToggleTaskId("open:task_99"))

        assertEquals(1_000_013, WearSurfaceMapper.computeWearVersionCode(13))
    }
}
