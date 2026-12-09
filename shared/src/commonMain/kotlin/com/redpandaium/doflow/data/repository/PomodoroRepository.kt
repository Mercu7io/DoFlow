package com.redpandaium.doflow.data.repository

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.cash.sqldelight.coroutines.mapToOne
import com.redpandaium.doflow.db.DoFlowDatabase
import com.redpandaium.doflow.domain.model.PomodoroMode
import com.redpandaium.doflow.domain.model.PomodoroSessionItem
import com.redpandaium.doflow.util.DateHelpers
import com.redpandaium.doflow.util.UuidGenerator
import com.redpandaium.doflow.util.currentEpochMillis
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class PomodoroRepository(
    private val database: DoFlowDatabase,
    private val syncQueueRepository: SyncQueueRepository
) {
    private val queries = database.pomodoroSessionsQueries

    fun observeRecentSessions(): Flow<List<PomodoroSessionItem>> {
        return queries.selectRecentSessions()
            .asFlow()
            .mapToList(Dispatchers.IO)
            .map { rows ->
                rows.map { row ->
                    PomodoroSessionItem(
                        id = row.id,
                        taskId = row.task_id,
                        projectId = row.project_id,
                        mode = runCatching { PomodoroMode.valueOf(row.mode) }.getOrDefault(PomodoroMode.FOCUS),
                        plannedMinutes = row.planned_minutes,
                        actualSeconds = row.actual_seconds,
                        startedAt = row.started_at,
                        endedAt = row.ended_at,
                        completed = row.completed,
                        remoteTimeEntryId = row.remote_time_entry_id,
                        note = row.note,
                        synced = row.synced
                    )
                }
            }
    }

    fun observeTodayFocusMinutes(): Flow<Int> {
        val dayStart = DateHelpers.dayStartMillis()
        return queries.selectTodayFocusSeconds(dayStart)
            .asFlow()
            .mapToOne(Dispatchers.IO)
            .map { totalSec -> ((totalSec ?: 0L) / 60L).toInt() }
    }

    suspend fun recordSession(
        taskId: String?,
        projectId: String?,
        mode: PomodoroMode,
        plannedMinutes: Int,
        actualSeconds: Int,
        startedAt: Long,
        endedAt: Long,
        completed: Boolean,
        note: String = ""
    ): PomodoroSessionItem = withContext(Dispatchers.IO) {
        val id = UuidGenerator.nextUuid()
        val session = PomodoroSessionItem(
            id = id,
            taskId = taskId,
            projectId = projectId,
            mode = mode,
            plannedMinutes = plannedMinutes,
            actualSeconds = actualSeconds,
            startedAt = startedAt,
            endedAt = endedAt,
            completed = completed,
            note = note,
            synced = false
        )
        database.transaction {
            queries.upsertSession(
                id = session.id,
                task_id = session.taskId,
                project_id = session.projectId,
                mode = session.mode.name,
                planned_minutes = session.plannedMinutes,
                actual_seconds = session.actualSeconds,
                started_at = session.startedAt,
                ended_at = session.endedAt,
                completed = session.completed,
                remote_time_entry_id = null,
                note = session.note,
                synced = false
            )
            if (mode == PomodoroMode.FOCUS && actualSeconds >= 10) {
                val payload = Json.encodeToString(
                    buildJsonObject {
                        if (taskId != null) put("taskId", taskId)
                        put("startedAt", startedAt)
                        put("endedAt", endedAt)
                        put("note", note.ifBlank { "Pomodoro Focus (${actualSeconds / 60}m)" })
                    }
                )
                syncQueueRepository.enqueueInTransaction(
                    entityType = "time_entry",
                    entityId = id,
                    fieldName = "create",
                    payloadJson = payload,
                    operationKind = "TIME_ENTRY",
                    timestampMillis = currentEpochMillis()
                )
            }
        }
        session
    }

    suspend fun markSynced(sessionId: String, remoteTimeEntryId: String?) = withContext(Dispatchers.IO) {
        queries.markSessionSynced(remoteTimeEntryId, sessionId)
    }
}
