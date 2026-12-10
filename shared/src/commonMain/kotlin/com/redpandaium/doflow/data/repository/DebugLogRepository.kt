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
            val clean = sanitize(message).take(2000)
            queries.insertLog(
                level = level,
                tag = tag,
                message = clean,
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
                appendLine("[${formatLocalDateTimeShort(row.created_at)}] [${row.level}] [${row.tag}] ${sanitize(row.message)}")
            }
        }
    }

    private fun sanitize(raw: String): String {
        return raw
            .replace(BEARER_REGEX, "$1[REDACTED]")
            .replace(SECRET_PARAM_REGEX, "$1[REDACTED]")
            .replace(OPENTODO_TOKEN_REGEX, "ot_[REDACTED]")
    }

    suspend fun clearLogs() = withContext(Dispatchers.IO) {
        queries.clearDebugLogs()
    }

    private companion object {
        val BEARER_REGEX = Regex("(?i)(Bearer\\s+)[A-Za-z0-9._\\-+/=]+")
        val SECRET_PARAM_REGEX = Regex("(?i)((?:password|passphrase|secret|token|cookie)\\s*[:=]\\s*)[^\\s,;\"'}]+")
        val OPENTODO_TOKEN_REGEX = Regex("ot_[A-Za-z0-9_\\-]{8,}")
    }
}
