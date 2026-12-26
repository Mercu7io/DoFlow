package com.redpandaium.doflow.ui.components

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import com.redpandaium.doflow.domain.model.ProjectItem
import kotlinx.coroutines.delay

/**
 * Sibling-scoped drag-and-drop reorder state for multi-level sidebar project lists.
 * While dragging a parent list, callers can pass `setOfNotNull(state.draggedProjectId)`
 * into `forceCollapsed` so the parent drags as a compact single row carrying its subtree.
 */
@Stable
class ProjectDragReorderState(
    val lazyListState: LazyListState
) {
    var draggedProjectId: String? by mutableStateOf(null)
        private set

    private var activeParentId: String? = null
    private var initialAllIds: List<String> = emptyList()
    var workingSiblingIds: List<String> by mutableStateOf(emptyList())
        private set
    private var workingProjects: List<ProjectItem> = emptyList()

    var draggingOffsetY: Float by mutableFloatStateOf(0f)
        private set

    var autoScrollSpeed: Float by mutableFloatStateOf(0f)
        private set

    val isDragging: Boolean get() = draggedProjectId != null

    fun projectsForDisplay(source: List<ProjectItem>): List<ProjectItem> {
        val currentId = draggedProjectId ?: return source
        if (workingSiblingIds.isEmpty()) return source
        val reorderedIds = ProjectTreeBuilder.applySiblingReorder(source, activeParentId, workingSiblingIds)
        val byId = source.associateBy { it.id }
        val result = reorderedIds.mapNotNull { byId[it] }
        return if (result.size == source.size && result.any { it.id == currentId }) result else source
    }

    fun startDrag(
        project: ProjectItem,
        allProjects: List<ProjectItem>,
        siblingIds: List<String>
    ) {
        if (siblingIds.size <= 1 || project.id !in siblingIds) return
        val activeIds = allProjects.mapTo(HashSet()) { it.id }
        draggedProjectId = project.id
        activeParentId = project.parentId?.takeIf { it in activeIds && it != project.id }
        workingSiblingIds = siblingIds
        workingProjects = allProjects
        initialAllIds = allProjects.map { it.id }
        draggingOffsetY = 0f
        autoScrollSpeed = 0f
    }

    fun updateDragDelta(deltaY: Float, edgeZonePx: Float, onSwap: () -> Unit) {
        val currentId = draggedProjectId ?: return
        draggingOffsetY += deltaY

        val layoutInfo = lazyListState.layoutInfo
        val visible = layoutInfo.visibleItemsInfo
        val draggedInfo = visible.firstOrNull { it.key == currentId } ?: return
        val spacing = layoutInfo.mainAxisItemSpacing.toFloat()
        val draggedCenter = draggedInfo.offset + draggedInfo.size / 2f + draggingOffsetY

        val topEdge = layoutInfo.viewportStartOffset + edgeZonePx
        val bottomEdge = layoutInfo.viewportEndOffset - edgeZonePx
        autoScrollSpeed = when {
            draggedCenter < topEdge -> -((topEdge - draggedCenter).coerceAtMost(edgeZonePx) / edgeZonePx) * 14f
            draggedCenter > bottomEdge -> ((draggedCenter - bottomEdge).coerceAtMost(edgeZonePx) / edgeZonePx) * 14f
            else -> 0f
        }

        val currentIdx = workingSiblingIds.indexOf(currentId)
        if (currentIdx < 0) return

        // Try swapping downward with next sibling
        if (currentIdx < workingSiblingIds.lastIndex) {
            val nextId = workingSiblingIds[currentIdx + 1]
            val nextInfo = visible.firstOrNull { it.key == nextId }
            if (nextInfo != null) {
                val nextCenter = nextInfo.offset + nextInfo.size / 2f
                if (draggedCenter > nextCenter) {
                    workingSiblingIds = swap(workingSiblingIds, currentIdx, currentIdx + 1)
                    draggingOffsetY -= (nextInfo.size + spacing)
                    onSwap()
                    return
                }
            }
        }

        // Try swapping upward with previous sibling
        if (currentIdx > 0) {
            val prevId = workingSiblingIds[currentIdx - 1]
            val prevInfo = visible.firstOrNull { it.key == prevId }
            if (prevInfo != null) {
                val prevCenter = prevInfo.offset + prevInfo.size / 2f
                if (draggedCenter < prevCenter) {
                    workingSiblingIds = swap(workingSiblingIds, currentIdx, currentIdx - 1)
                    draggingOffsetY += (prevInfo.size + spacing)
                    onSwap()
                }
            }
        }
    }

    fun finishDrag(onCommit: (List<String>) -> Unit) {
        val finalIds = if (draggedProjectId != null && workingSiblingIds.isNotEmpty()) {
            ProjectTreeBuilder.applySiblingReorder(workingProjects, activeParentId, workingSiblingIds)
        } else {
            emptyList()
        }
        val changed = finalIds.isNotEmpty() && finalIds != initialAllIds
        reset()
        if (changed) {
            onCommit(finalIds)
        }
    }

    fun cancelDrag() {
        reset()
    }

    private fun reset() {
        draggedProjectId = null
        activeParentId = null
        workingSiblingIds = emptyList()
        workingProjects = emptyList()
        initialAllIds = emptyList()
        draggingOffsetY = 0f
        autoScrollSpeed = 0f
    }

    private fun swap(list: List<String>, from: Int, to: Int): List<String> {
        val copy = list.toMutableList()
        val item = copy.removeAt(from)
        copy.add(to, item)
        return copy
    }
}

@Composable
fun rememberProjectDragReorderState(lazyListState: LazyListState): ProjectDragReorderState {
    val state = remember(lazyListState) { ProjectDragReorderState(lazyListState) }
    LaunchedEffect(state.isDragging) {
        while (state.isDragging) {
            val speed = state.autoScrollSpeed
            if (speed != 0f) {
                lazyListState.scrollBy(speed)
            }
            delay(16L)
        }
    }
    return state
}

@Composable
fun projectDragModifier(
    state: ProjectDragReorderState,
    project: ProjectItem,
    allProjects: List<ProjectItem>,
    siblingIds: List<String>,
    edgeZonePx: Float,
    immediate: Boolean,
    onStartHaptic: () -> Unit,
    onSwapHaptic: () -> Unit,
    onDraggingChange: (Boolean) -> Unit,
    onCommit: (List<String>) -> Unit
): Modifier {
    val curProject by rememberUpdatedState(project)
    val curAll by rememberUpdatedState(allProjects)
    val curSiblings by rememberUpdatedState(siblingIds)
    val curStartHaptic by rememberUpdatedState(onStartHaptic)
    val curSwapHaptic by rememberUpdatedState(onSwapHaptic)
    val curOnDraggingChange by rememberUpdatedState(onDraggingChange)
    val curCommit by rememberUpdatedState(onCommit)

    return Modifier.pointerInput(project.id, immediate) {
        if (immediate) {
            detectDragGestures(
                onDragStart = {
                    if (curSiblings.size > 1) {
                        state.startDrag(curProject, curAll, curSiblings)
                        curStartHaptic()
                        curOnDraggingChange(true)
                    }
                },
                onDrag = { change, dragAmount ->
                    if (state.draggedProjectId == curProject.id) {
                        change.consume()
                        state.updateDragDelta(dragAmount.y, edgeZonePx, curSwapHaptic)
                    }
                },
                onDragEnd = {
                    if (state.draggedProjectId == curProject.id) {
                        state.finishDrag(curCommit)
                        curOnDraggingChange(false)
                    }
                },
                onDragCancel = {
                    if (state.draggedProjectId == curProject.id) {
                        state.cancelDrag()
                        curOnDraggingChange(false)
                    }
                }
            )
        } else {
            detectDragGesturesAfterLongPress(
                onDragStart = {
                    if (curSiblings.size > 1) {
                        state.startDrag(curProject, curAll, curSiblings)
                        curStartHaptic()
                        curOnDraggingChange(true)
                    }
                },
                onDrag = { change, dragAmount ->
                    if (state.draggedProjectId == curProject.id) {
                        change.consume()
                        state.updateDragDelta(dragAmount.y, edgeZonePx, curSwapHaptic)
                    }
                },
                onDragEnd = {
                    if (state.draggedProjectId == curProject.id) {
                        state.finishDrag(curCommit)
                        curOnDraggingChange(false)
                    }
                },
                onDragCancel = {
                    if (state.draggedProjectId == curProject.id) {
                        state.cancelDrag()
                        curOnDraggingChange(false)
                    }
                }
            )
        }
    }
}
