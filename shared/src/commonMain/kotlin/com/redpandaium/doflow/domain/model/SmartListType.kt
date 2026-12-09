package com.redpandaium.doflow.domain.model

enum class SmartListType(val stableId: String, val accentHex: String) {
    MY_DAY("smart:my_day", "#2564CF"),
    IMPORTANT("smart:important", "#C50F1F"),
    PLANNED("smart:planned", "#038387"),
    ASSIGNED_TO_ME("smart:assigned", "#107C10"),
    TASKS("smart:tasks", "#5C2D91");

    companion object {
        fun fromStableId(id: String): SmartListType? = entries.firstOrNull { it.stableId == id }
    }
}

sealed interface TaskListSelection {
    val selectionId: String

    data class Smart(val type: SmartListType) : TaskListSelection {
        override val selectionId: String = type.stableId
    }

    data class CustomProject(val projectId: String) : TaskListSelection {
        override val selectionId: String = projectId
    }

    data class SavedView(val viewId: String) : TaskListSelection {
        override val selectionId: String = "view:$viewId"
    }

    data class Search(val query: String) : TaskListSelection {
        override val selectionId: String = "search:$query"
    }
}
