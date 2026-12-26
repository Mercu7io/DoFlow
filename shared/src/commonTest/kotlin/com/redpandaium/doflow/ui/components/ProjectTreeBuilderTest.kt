package com.redpandaium.doflow.ui.components

import com.redpandaium.doflow.domain.model.ProjectItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ProjectTreeBuilderTest {

    private fun project(
        id: String,
        parentId: String? = null,
        count: Int = 0,
        position: Double = 0.0
    ) = ProjectItem(
        id = id,
        name = id,
        parentId = parentId,
        activeTaskCount = count,
        position = position
    )

    @Test
    fun multiLevelTree_rollsUpDescendantCountsWhenCollapsed_andShowsOwnWhenExpanded() {
        val projects = listOf(
            project("spiritual", count = 2, position = 1000.0),
            project("study", parentId = "spiritual", count = 4, position = 2000.0),
            project("deep", parentId = "study", count = 3, position = 3000.0),
            project("prayer", parentId = "spiritual", count = 7, position = 4000.0),
            project("devs", count = 5, position = 5000.0)
        )

        // Expanded: every row shows its own count only
        val expanded = ProjectTreeBuilder.buildVisibleRows(projects, collapsedIds = emptySet())
        assertEquals(listOf("spiritual", "study", "deep", "prayer", "devs"), expanded.map { it.project.id })
        assertEquals(listOf(0, 1, 2, 1, 0), expanded.map { it.depth })
        assertEquals(listOf(2, 4, 3, 7, 5), expanded.map { it.displayCount })
        assertTrue(expanded[0].hasChildren)
        assertTrue(expanded[1].hasChildren)
        assertFalse(expanded[2].hasChildren)

        // Collapsed root: children hidden, count = 2 + 4 + 3 + 7 = 16 (no double counting even when child also collapsed)
        val collapsed = ProjectTreeBuilder.buildVisibleRows(projects, collapsedIds = setOf("spiritual", "study"))
        assertEquals(listOf("spiritual", "devs"), collapsed.map { it.project.id })
        assertEquals(16, collapsed[0].displayCount)
        assertTrue(collapsed[0].isCollapsed)
        assertEquals(5, collapsed[1].displayCount)

        // Auto-expand ancestors when selecting hidden grandchild
        val autoExpanded = ProjectTreeBuilder.ancestorIdsOf(projects, "deep")
        assertEquals(setOf("study", "spiritual"), autoExpanded)
        val revealed = ProjectTreeBuilder.buildVisibleRows(
            projects = projects,
            collapsedIds = setOf("spiritual", "study"),
            forceExpandedIds = autoExpanded
        )
        assertEquals(listOf("spiritual", "study", "deep", "prayer", "devs"), revealed.map { it.project.id })
        assertEquals(listOf(2, 4, 3, 7, 5), revealed.map { it.displayCount })
    }

    @Test
    fun cycleAndOrphanProjects_doNotLoopOrDropRows() {
        val projects = listOf(
            project("a", parentId = "b", count = 1),
            project("b", parentId = "a", count = 2),
            project("self", parentId = "self", count = 3),
            project("orphan", parentId = "missing", count = 4)
        )
        val rows = ProjectTreeBuilder.buildVisibleRows(projects, collapsedIds = emptySet())
        assertEquals(setOf("a", "b", "self", "orphan"), rows.map { it.project.id }.toSet())
        assertEquals(4, rows.size)
        assertEquals(emptySet(), ProjectTreeBuilder.ancestorIdsOf(projects, "self"))
        assertTrue(ProjectTreeBuilder.ancestorIdsOf(projects, "a").contains("b"))
    }

    @Test
    fun moveSibling_keepsSubtreeAttachedAndRespectsSiblingBounds() {
        val projects = listOf(
            project("p1", count = 1, position = 1000.0),
            project("c1a", parentId = "p1", count = 2, position = 2000.0),
            project("c1b", parentId = "p1", count = 3, position = 3000.0),
            project("p2", count = 4, position = 4000.0)
        )

        // Moving p1 down swaps p1+children past p2
        val movedParent = ProjectTreeBuilder.moveSibling(projects, "p1", +1)
        assertEquals(listOf("p2", "p1", "c1a", "c1b"), movedParent)

        // Moving c1b up swaps only within p1's children
        val movedChild = ProjectTreeBuilder.moveSibling(projects, "c1b", -1)
        assertEquals(listOf("p1", "c1b", "c1a", "p2"), movedChild)

        // Moving out of bounds returns null (no-op)
        assertNull(ProjectTreeBuilder.moveSibling(projects, "p1", -1))
        assertNull(ProjectTreeBuilder.moveSibling(projects, "c1b", +1))

        // Visual indent clamps deeply nested items
        assertEquals(70, ProjectTreeBuilder.visualIndentDp(12))
    }
}
