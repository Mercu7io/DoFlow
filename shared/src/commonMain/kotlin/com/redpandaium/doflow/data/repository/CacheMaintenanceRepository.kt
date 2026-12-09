package com.redpandaium.doflow.data.repository

import com.redpandaium.doflow.db.DoFlowDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class CacheMaintenanceRepository(
    private val database: DoFlowDatabase,
    private val settingsRepository: SettingsRepository
) {
    suspend fun clearLocalCache() = withContext(Dispatchers.IO) {
        database.transaction {
            database.labelsQueries.hardDeleteAllTaskLabels()
            database.labelsQueries.hardDeleteAllLabels()
            database.subtasksQueries.hardDeleteAllSubtasks()
            database.tasksQueries.hardDeleteAllTasks()
            database.projectsQueries.hardDeleteAllProjects()
            database.pomodoroSessionsQueries.hardDeleteAllPomodoroSessions()
            database.syncQueueQueries.clearSyncQueue()
        }
        settingsRepository.resetSyncState()
    }
}
