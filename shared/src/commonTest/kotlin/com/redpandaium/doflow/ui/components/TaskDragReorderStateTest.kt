package com.redpandaium.doflow.ui.components

import androidx.compose.foundation.lazy.LazyListState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TaskDragReorderStateTest {

    @Test
    fun moveItem_reordersWithinBoundsAndNoOpsOutOfBounds() {
        val items = listOf("a", "b", "c", "d")
        assertEquals(listOf("b", "c", "a", "d"), TaskDragReorderState.moveItem(items, 0, 2))
        assertEquals(listOf("a", "d", "b", "c"), TaskDragReorderState.moveItem(items, 3, 1))
        assertEquals(items, TaskDragReorderState.moveItem(items, -1, 2))
        assertEquals(items, TaskDragReorderState.moveItem(items, 0, 10))
        assertEquals(items, TaskDragReorderState.moveItem(items, 2, 2))
    }

    @Test
    fun mergeSectionOrder_updatesOnlyTargetedSectionSlots() {
        val allOpen = listOf("b1", "u1", "b2", "u2", "u3")
        val merged = TaskDragReorderState.mergeSectionOrder(
            allOpenIds = allOpen,
            reorderedSectionIds = listOf("u3", "u1", "u2")
        )
        assertEquals(listOf("b1", "u3", "b2", "u1", "u2"), merged)
    }

    @Test
    fun finishDrag_returnsNullWhenOrderIsUnchanged() {
        val state = TaskDragReorderState(LazyListState())
        state.startDrag("main", "a", listOf("a", "b", "c"))
        assertNull(state.finishDrag())
    }
}
