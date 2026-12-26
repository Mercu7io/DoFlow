package com.redpandaium.doflow.ui.components

import com.redpandaium.doflow.domain.model.ProjectItem

/**
 * Single flattened row of a multi-level project hierarchy for sidebar rendering.
 *
 * - [displayCount] is the node's own active count when expanded, and the sum of its own
 *   count plus all descendant sublists when collapsed.
 * - [siblingIds] lists the ordered sibling IDs sharing the same effective parent so
 *   drag-and-drop and keyboard Move Up/Down stay strictly within one sibling group.
 */
data class FlattenedProjectRow(
    val project: ProjectItem,
    val depth: Int,
    val hasChildren: Boolean,
    val isCollapsed: Boolean,
    val displayCount: Int,
    val siblingIds: List<String>
)

object ProjectTreeBuilder {
    const val MAX_VISUAL_DEPTH = 5

    /**
     * Flattens an arbitrarily nested list of projects in depth-first order while guarding
     * against corrupt `parentId` cycles. Orphaned nodes whose `parentId` is absent from
     * [projects] are promoted to root level.
     */
    fun buildVisibleRows(
        projects: List<ProjectItem>,
        collapsedIds: Set<String>,
        forceExpandedIds: Set<String> = emptySet()
    ): List<FlattenedProjectRow> {
        if (projects.isEmpty()) return emptyList()
        val activeIds = projects.mapTo(HashSet()) { it.id }
        val byParent = LinkedHashMap<String?, MutableList<ProjectItem>>()
        for (p in projects) {
            val effectiveParent = p.parentId?.takeIf { it in activeIds && it != p.id }
            byParent.getOrPut(effectiveParent) { mutableListOf() }.add(p)
        }

        val subtreeCountCache = HashMap<String, Int>()
        val byId = projects.associateBy { it.id }

        fun subtreeCount(id: String, stack: HashSet<String>): Int {
            subtreeCountCache[id]?.let { return it }
            if (!stack.add(id)) return 0
            val own = byId[id]?.activeTaskCount ?: 0
            val childrenTotal = byParent[id].orEmpty().sumOf { child -> subtreeCount(child.id, stack) }
            stack.remove(id)
            val total = own + childrenTotal
            subtreeCountCache[id] = total
            return total
        }

        val result = mutableListOf<FlattenedProjectRow>()
        val visited = HashSet<String>()

        fun markSubtreeHidden(id: String) {
            for (child in byParent[id].orEmpty()) {
                if (visited.add(child.id)) {
                    markSubtreeHidden(child.id)
                }
            }
        }

        fun visit(nodes: List<ProjectItem>, depth: Int) {
            val siblingIds = nodes.map { it.id }
            for (node in nodes) {
                if (!visited.add(node.id)) continue
                val children = byParent[node.id].orEmpty().filter { it.id !in visited }
                val hasChildren = children.isNotEmpty()
                val isCollapsed = hasChildren && node.id in collapsedIds && node.id !in forceExpandedIds
                val count = if (isCollapsed) subtreeCount(node.id, HashSet()) else node.activeTaskCount
                result.add(
                    FlattenedProjectRow(
                        project = node,
                        depth = depth,
                        hasChildren = hasChildren,
                        isCollapsed = isCollapsed,
                        displayCount = count,
                        siblingIds = siblingIds
                    )
                )
                if (hasChildren) {
                    if (!isCollapsed) {
                        visit(children, depth + 1)
                    } else {
                        markSubtreeHidden(node.id)
                    }
                }
            }
        }

        visit(byParent[null].orEmpty(), depth = 0)

        // Safety net: if a cycle existed solely among non-root nodes, emit remaining unvisited nodes at root level
        val remaining = projects.filter { it.id !in visited }
        if (remaining.isNotEmpty()) {
            val remainingIds = remaining.map { it.id }
            for (node in remaining) {
                if (!visited.add(node.id)) continue
                result.add(
                    FlattenedProjectRow(
                        project = node,
                        depth = 0,
                        hasChildren = false,
                        isCollapsed = false,
                        displayCount = node.activeTaskCount,
                        siblingIds = remainingIds
                    )
                )
            }
        }

        return result
    }

    /**
     * Walks up the `parentId` chain of [targetProjectId] (cycle-safe) and returns all
     * ancestor IDs so navigating to a hidden nested sublist auto-expands its parents.
     */
    fun ancestorIdsOf(projects: List<ProjectItem>, targetProjectId: String?): Set<String> {
        if (targetProjectId.isNullOrBlank() || projects.isEmpty()) return emptySet()
        val byId = projects.associateBy { it.id }
        val ancestors = LinkedHashSet<String>()
        val visited = hashSetOf(targetProjectId)
        var cursor = byId[targetProjectId]?.parentId
        while (cursor != null && visited.add(cursor)) {
            if (cursor in byId) {
                ancestors.add(cursor)
                cursor = byId[cursor]?.parentId
            } else {
                break
            }
        }
        return ancestors
    }

    /**
     * Returns a complete flat ordering of all project IDs after reordering one sibling group
     * ([newSiblingOrder]), keeping every descendant attached directly beneath its parent.
     */
    fun applySiblingReorder(
        projects: List<ProjectItem>,
        parentId: String?,
        newSiblingOrder: List<String>
    ): List<String> {
        if (projects.isEmpty() || newSiblingOrder.size <= 1) return projects.map { it.id }
        val activeIds = projects.mapTo(HashSet()) { it.id }
        val effectiveTargetParent = parentId?.takeIf { it in activeIds }
        val byParent = LinkedHashMap<String?, MutableList<ProjectItem>>()
        for (p in projects) {
            val eff = p.parentId?.takeIf { it in activeIds && it != p.id }
            byParent.getOrPut(eff) { mutableListOf() }.add(p)
        }

        val rank = newSiblingOrder.withIndex().associate { (idx, id) -> id to idx }
        val targetList = byParent[effectiveTargetParent] ?: return projects.map { it.id }
        targetList.sortWith(compareBy { rank[it.id] ?: Int.MAX_VALUE })

        val ordered = mutableListOf<String>()
        val visited = HashSet<String>()
        fun emit(effParent: String?) {
            for (node in byParent[effParent].orEmpty()) {
                if (!visited.add(node.id)) continue
                ordered.add(node.id)
                emit(node.id)
            }
        }
        emit(null)
        projects.forEach { if (visited.add(it.id)) ordered.add(it.id) }
        return ordered
    }

    /**
     * Convenience wrapper moving [projectId] by [direction] (-1 up, +1 down) within its
     * sibling group while keeping subtrees intact. Returns null if the move is a no-op.
     */
    fun moveSibling(
        projects: List<ProjectItem>,
        projectId: String,
        direction: Int
    ): List<String>? {
        if (direction == 0 || projects.isEmpty()) return null
        val activeIds = projects.mapTo(HashSet()) { it.id }
        val target = projects.firstOrNull { it.id == projectId } ?: return null
        val effParent = target.parentId?.takeIf { it in activeIds && it != target.id }
        val siblings = projects.filter { p ->
            p.parentId?.takeIf { it in activeIds && it != p.id } == effParent
        }
        val fromIdx = siblings.indexOfFirst { it.id == projectId }
        val toIdx = fromIdx + direction
        if (fromIdx < 0 || toIdx !in siblings.indices) return null
        val newOrder = siblings.map { it.id }.toMutableList()
        val moved = newOrder.removeAt(fromIdx)
        newOrder.add(toIdx, moved)
        return applySiblingReorder(projects, effParent, newOrder)
    }

    fun visualIndentDp(depth: Int): Int = depth.coerceIn(0, MAX_VISUAL_DEPTH) * 14
}
