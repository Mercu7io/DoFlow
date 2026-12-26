package com.redpandaium.doflow.ui.components

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import com.redpandaium.doflow.domain.model.TaskItem
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.delay

@Stable
class TaskDragReorderState(
    val lazyListState: LazyListState
) {
    var activeContainerKey: String? by mutableStateOf(null)
        private set

    var draggedTaskId: String? by mutableStateOf(null)
        private set

    var workingIds: List<String> by mutableStateOf(emptyList())
        private set

    private var initialIdsSnapshot: List<String> = emptyList()

    var draggingOffsetY: Float by mutableFloatStateOf(0f)
        private set

    var autoScrollSpeed: Float by mutableFloatStateOf(0f)
        private set

    val isDragging: Boolean get() = draggedTaskId != null

    fun orderedTasksFor(containerKey: String, source: List<TaskItem>): List<TaskItem> {
        if (activeContainerKey != containerKey || draggedTaskId == null || workingIds.isEmpty()) {
            return source
        }
        val byId = source.associateBy { it.id }
        val ordered = workingIds.mapNotNull { byId[it] }
        return if (ordered.size == source.size) ordered else source
    }

    fun startDrag(containerKey: String, taskId: String, initialIds: List<String>) {
        if (initialIds.size <= 1 || taskId !in initialIds) return
        activeContainerKey = containerKey
        draggedTaskId = taskId
        workingIds = initialIds
        initialIdsSnapshot = initialIds
        draggingOffsetY = 0f
        autoScrollSpeed = 0f
    }

    fun updateDragDelta(deltaY: Float, edgeZonePx: Float, onSwap: () -> Unit) {
        val currentId = draggedTaskId ?: return
        draggingOffsetY += deltaY

        val layoutInfo = lazyListState.layoutInfo
        val visible = layoutInfo.visibleItemsInfo
        val draggedInfo = visible.firstOrNull { it.key == currentId } ?: return
        val spacing = layoutInfo.mainAxisItemSpacing.toFloat()
        val draggedCenter = draggedInfo.offset + draggedInfo.size / 2f + draggingOffsetY

        // Update auto-scroll velocity when near viewport edges
        val topEdge = layoutInfo.viewportStartOffset + edgeZonePx
        val bottomEdge = layoutInfo.viewportEndOffset - edgeZonePx
        autoScrollSpeed = when {
            draggedCenter < topEdge -> -((topEdge - draggedCenter).coerceAtMost(edgeZonePx) / edgeZonePx) * 18f
            draggedCenter > bottomEdge -> ((draggedCenter - bottomEdge).coerceAtMost(edgeZonePx) / edgeZonePx) * 18f
            else -> 0f
        }

        val currentIdx = workingIds.indexOf(currentId)
        if (currentIdx < 0) return

        // Try swapping downward
        if (currentIdx < workingIds.lastIndex) {
            val nextId = workingIds[currentIdx + 1]
            val nextInfo = visible.firstOrNull { it.key == nextId }
            if (nextInfo != null) {
                val nextCenter = nextInfo.offset + nextInfo.size / 2f
                if (draggedCenter > nextCenter) {
                    workingIds = moveItem(workingIds, currentIdx, currentIdx + 1)
                    draggingOffsetY -= (nextInfo.size + spacing)
                    onSwap()
                    return
                }
            }
        }

        // Try swapping upward
        if (currentIdx > 0) {
            val prevId = workingIds[currentIdx - 1]
            val prevInfo = visible.firstOrNull { it.key == prevId }
            if (prevInfo != null) {
                val prevCenter = prevInfo.offset + prevInfo.size / 2f
                if (draggedCenter < prevCenter) {
                    workingIds = moveItem(workingIds, currentIdx, currentIdx - 1)
                    draggingOffsetY += (prevInfo.size + spacing)
                    onSwap()
                }
            }
        }
    }

    fun finishDrag(): Pair<String, List<String>>? {
        val key = activeContainerKey
        val ids = workingIds
        val changed = ids != initialIdsSnapshot
        clear()
        return if (key != null && ids.isNotEmpty() && changed) key to ids else null
    }

    fun cancelDrag() {
        clear()
    }

    private fun clear() {
        activeContainerKey = null
        draggedTaskId = null
        workingIds = emptyList()
        initialIdsSnapshot = emptyList()
        draggingOffsetY = 0f
        autoScrollSpeed = 0f
    }

    companion object {
        fun moveItem(ids: List<String>, fromIndex: Int, toIndex: Int): List<String> {
            if (fromIndex !in ids.indices || toIndex !in ids.indices || fromIndex == toIndex) {
                return ids
            }
            val mutable = ids.toMutableList()
            val item = mutable.removeAt(fromIndex)
            mutable.add(toIndex, item)
            return mutable
        }

        /**
         * Replaces the relative order of [sectionIds] inside [allOpenIds] with [reorderedSectionIds],
         * preserving all other sections' slots untouched.
         */
        fun mergeSectionOrder(
            allOpenIds: List<String>,
            reorderedSectionIds: List<String>
        ): List<String> {
            val sectionSet = reorderedSectionIds.toSet()
            if (sectionSet.isEmpty()) return allOpenIds
            var cursor = 0
            return allOpenIds.map { id ->
                if (id in sectionSet && cursor < reorderedSectionIds.size) {
                    reorderedSectionIds[cursor++]
                } else {
                    id
                }
            }
        }
    }
}

@Composable
fun rememberTaskDragReorderState(): TaskDragReorderState {
    val listState = rememberLazyListState()
    val dragState = remember(listState) { TaskDragReorderState(listState) }

    LaunchedEffect(dragState.draggedTaskId) {
        while (dragState.isDragging) {
            val speed = dragState.autoScrollSpeed
            if (speed != 0f) {
                dragState.lazyListState.scrollBy(speed)
            }
            delay(16L)
        }
    }
    return dragState
}

@Composable
fun Modifier.longPressDragReorder(
    enabled: Boolean,
    dragState: TaskDragReorderState,
    containerKey: String,
    taskId: String,
    currentIdsProvider: () -> List<String>,
    edgeZonePx: Float,
    onDragStartHaptic: () -> Unit,
    onSwapHaptic: () -> Unit,
    onDrop: (containerKey: String, finalIds: List<String>) -> Unit
): Modifier {
    val latestIds by rememberUpdatedState(currentIdsProvider)
    val latestStartHaptic by rememberUpdatedState(onDragStartHaptic)
    val latestSwapHaptic by rememberUpdatedState(onSwapHaptic)
    val latestDrop by rememberUpdatedState(onDrop)

    if (!enabled) return this
    return this.pointerInput(dragState, containerKey, taskId) {
        detectDragGesturesAfterLongPress(
            onDragStart = {
                latestStartHaptic()
                dragState.startDrag(containerKey, taskId, latestIds())
            },
            onDragCancel = {
                dragState.cancelDrag()
            },
            onDragEnd = {
                val result = dragState.finishDrag()
                if (result != null) {
                    latestDrop(result.first, result.second)
                }
            },
            onDrag = { change, dragAmount ->
                change.consume()
                dragState.updateDragDelta(dragAmount.y, edgeZonePx, latestSwapHaptic)
            }
        )
    }
}

/**
 * Immediate 0ms vertical drag modifier for desktop mouse drag handles.
 * Keyed stably on `(dragState, containerKey, taskId)` so reordering never cancels the drag.
 */
@Composable
fun Modifier.immediateDragReorder(
    enabled: Boolean,
    dragState: TaskDragReorderState,
    containerKey: String,
    taskId: String,
    currentIdsProvider: () -> List<String>,
    edgeZonePx: Float,
    onDragStartHaptic: () -> Unit,
    onSwapHaptic: () -> Unit,
    onDrop: (containerKey: String, finalIds: List<String>) -> Unit
): Modifier {
    val latestIds by rememberUpdatedState(currentIdsProvider)
    val latestStartHaptic by rememberUpdatedState(onDragStartHaptic)
    val latestSwapHaptic by rememberUpdatedState(onSwapHaptic)
    val latestDrop by rememberUpdatedState(onDrop)

    if (!enabled) return this
    return this.pointerInput(dragState, containerKey, taskId) {
        detectDragGestures(
            onDragStart = {
                latestStartHaptic()
                dragState.startDrag(containerKey, taskId, latestIds())
            },
            onDragCancel = {
                dragState.cancelDrag()
            },
            onDragEnd = {
                val result = dragState.finishDrag()
                if (result != null) {
                    latestDrop(result.first, result.second)
                }
            },
            onDrag = { change, dragAmount ->
                change.consume()
                dragState.updateDragDelta(dragAmount.y, edgeZonePx, latestSwapHaptic)
            }
        )
    }
}
