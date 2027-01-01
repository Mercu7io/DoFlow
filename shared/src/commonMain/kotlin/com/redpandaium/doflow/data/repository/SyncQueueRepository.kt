package com.redpandaium.doflow.data.repository

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.cash.sqldelight.coroutines.mapToOne
import com.redpandaium.doflow.db.DoFlowDatabase
import com.redpandaium.doflow.db.SyncQueue
import com.redpandaium.doflow.util.UuidGenerator
import com.redpandaium.doflow.util.currentEpochMillis
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlin.math.min

class SyncQueueRepository(
    private val database: DoFlowDatabase
) {
    private val queries = database.syncQueueQueries

    fun observePendingCount(): Flow<Int> {
        return queries.selectPendingCount()
            .asFlow()
            .mapToOne(Dispatchers.IO)
            .map { it.toInt() }
    }

    fun observePendingActivitySignal(): Flow<Pair<Int, Long>> {
        return combine(
            observePendingCount(),
            queries.selectLatestPendingActivity().asFlow().mapToOne(Dispatchers.IO)
        ) { count, latestTs -> count to latestTs }
    }

    suspend fun hasPendingByEntityType(entityType: String): Boolean = withContext(Dispatchers.IO) {
        queries.hasPendingByEntityType(entityType).executeAsOneOrNull() != null
    }

    fun observeStuckOrRejectedMutations(): Flow<List<SyncQueue>> {
        return queries.selectStuckOrRejectedMutations()
            .asFlow()
            .mapToList(Dispatchers.IO)
    }

    suspend fun getStuckOrRejectedMutations(): List<SyncQueue> = withContext(Dispatchers.IO) {
        queries.selectStuckOrRejectedMutations().executeAsList()
    }

    suspend fun retryAllStuckOrRejected() = withContext(Dispatchers.IO) {
        queries.retryAllStuckOrRejected()
    }

    internal fun selectStuckTaskIdsInTx(): List<String> {
        return queries.selectStuckOrRejectedMutations().executeAsList()
            .filter { it.entity_type == "task" }
            .map { it.entity_id }
            .distinct()
    }

    internal fun discardAllStuckOrRejectedInTx() {
        queries.discardAllStuckOrRejected()
    }

    internal fun hasQueuedForEntityInTx(entityType: String, entityId: String): Boolean {
        return queries.countActiveForEntity(entityType, entityId).executeAsOne() > 0L
    }

    internal fun hasQueuedForEntityFieldInTx(entityType: String, entityId: String, fieldName: String): Boolean {
        return queries.countActiveForEntityField(entityType, entityId, fieldName).executeAsOne() > 0L
    }

    suspend fun getPendingMutations(nowMillis: Long = currentEpochMillis()): List<SyncQueue> =
        withContext(Dispatchers.IO) {
            queries.selectPendingMutations(nowMillis).executeAsList()
        }

    suspend fun getAllQueued(): List<SyncQueue> = withContext(Dispatchers.IO) {
        queries.selectAllQueued().executeAsList()
    }

    /** Must be called inside or outside an existing transaction. */
    fun enqueueInTransaction(
        entityType: String,
        entityId: String,
        fieldName: String,
        payloadJson: String,
        operationKind: String,
        timestampMillis: Long = currentEpochMillis()
    ) {
        if (operationKind == "CRDT_OP") {
            queries.deletePendingByKey(entityType, entityId, fieldName, operationKind)
        }
        val queueId = "$entityType:$entityId:$fieldName:${UuidGenerator.nextUuid().take(8)}"
        val opId = UuidGenerator.nextUuid()
        queries.enqueueMutation(
            id = queueId,
            op_id = opId,
            entity_type = entityType,
            entity_id = entityId,
            field_name = fieldName,
            payload_json = payloadJson,
            operation_kind = operationKind,
            client_timestamp = timestampMillis,
            retry_count = 0,
            max_retries = DEFAULT_MAX_RETRIES,
            last_error = null,
            status = "PENDING",
            next_attempt_at = 0L
        )
    }

    suspend fun enqueue(
        entityType: String,
        entityId: String,
        fieldName: String,
        payloadJson: String,
        operationKind: String,
        timestampMillis: Long = currentEpochMillis()
    ) = withContext(Dispatchers.IO) {
        enqueueInTransaction(entityType, entityId, fieldName, payloadJson, operationKind, timestampMillis)
    }

    suspend fun markInFlight(id: String) = withContext(Dispatchers.IO) {
        queries.markInFlight(id)
    }

    suspend fun markSucceeded(id: String) = withContext(Dispatchers.IO) {
        queries.deleteQueuedById(id)
    }

    suspend fun incrementRetry(id: String, currentRetryCount: Int, errorMessage: String) =
        withContext(Dispatchers.IO) {
            val backoffSeconds = min(300L, (1L shl min(currentRetryCount, 8)) * 5L)
            val nextAttempt = currentEpochMillis() + backoffSeconds * 1000L
            queries.incrementRetry(
                last_error = errorMessage.take(500),
                next_attempt_at = nextAttempt,
                id = id
            )
        }

    /** Defers a mutation after a transient offline/gateway error without consuming retry budget. */
    suspend fun deferDueToOffline(id: String, errorMessage: String, cooldownMillis: Long = 5_000L) =
        withContext(Dispatchers.IO) {
            queries.deferOfflineRetry(
                last_error = errorMessage.take(500),
                next_attempt_at = currentEpochMillis() + cooldownMillis,
                id = id
            )
        }

    /** Marks an op as permanently rejected by the server while retaining it to protect local data from overwrite/purge. */
    suspend fun markRejected(id: String, errorMessage: String) = withContext(Dispatchers.IO) {
        queries.markRejected(
            last_error = errorMessage.take(500),
            id = id
        )
    }

    suspend fun resetInFlightMutations() = withContext(Dispatchers.IO) {
        queries.resetInFlightMutations()
    }

    internal fun deleteQueuedForEntityInTx(entityType: String, entityId: String) {
        queries.deleteQueuedForEntity(entityType, entityId)
    }

    internal fun cancelOrUndoDeleteInTx(entityType: String, entityId: String, timestampMillis: Long) {
        val pendingCount = queries.countPendingByKey(entityType, entityId, "deleted_at", "CRDT_OP").executeAsOne()
        if (pendingCount > 0L) {
            queries.deletePendingByKey(entityType, entityId, "deleted_at", "CRDT_OP")
        } else {
            enqueueInTransaction(entityType, entityId, "deleted_at", "null", "CRDT_OP", timestampMillis)
        }
    }

    suspend fun clearAll() = withContext(Dispatchers.IO) {
        queries.clearSyncQueue()
    }

    companion object {
        const val DEFAULT_MAX_RETRIES = 6
    }
}
