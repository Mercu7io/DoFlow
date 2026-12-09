package com.redpandaium.doflow.data.repository

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.redpandaium.doflow.db.DoFlowDatabase
import com.redpandaium.doflow.domain.model.DebugLogItem
import com.redpandaium.doflow.util.currentEpochMillis
import com.redpandaium.doflow.util.formatLocalDateTimeShort
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class DebugLogRepository(
    private val database: DoFlowDatabase
) {
    private val queries = database.appMetaQueries

    fun observeLogs(): Flow<List<DebugLogItem>> {
        return queries.selectRecentLogs()
            .asFlow()
            .mapToList(Dispatchers.IO)
            .map { rows ->
                rows.map { row ->
                    DebugLogItem(
                        id = row.id,
                        level = row.level,
                        tag = row.tag,
                        message = row.message,
                        createdAt = row.created_at
                    )
                }
            }
    }

    suspend fun log(level: String, tag: String, message: String) = withContext(Dispatchers.IO) {
        runCatching {
            queries.insertLog(
                level = level,
                tag = tag,
                message = message.take(2000),
                created_at = currentEpochMillis()
            )
        }
    }

    suspend fun exportLogsText(): String = withContext(Dispatchers.IO) {
        val rows = queries.selectRecentLogs().executeAsList().reversed()
        buildString {
            appendLine("=== DoFlow Diagnostic Log ===")
            appendLine("Generated: ${formatLocalDateTimeShort(currentEpochMillis())}")
            appendLine("Entries: ${rows.size}")
            appendLine()
            for (row in rows) {
                appendLine("[${formatLocalDateTimeShort(row.created_at)}] [${row.level}] [${row.tag}] ${row.message}")
            }
        }
    }

    suspend fun clearLogs() = withContext(Dispatchers.IO) {
        queries.clearDebugLogs()
    }
}
