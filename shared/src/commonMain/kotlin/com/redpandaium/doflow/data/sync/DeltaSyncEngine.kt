package com.redpandaium.doflow.data.sync

import com.redpandaium.doflow.data.remote.HttpClientFactory
import com.redpandaium.doflow.data.remote.OpenTodoApiClient
import com.redpandaium.doflow.data.remote.OpenTodoApiException
import com.redpandaium.doflow.data.remote.dto.CreateTimeEntryRequestDto
import com.redpandaium.doflow.data.remote.dto.CustomFieldDto
import com.redpandaium.doflow.data.remote.dto.LabelDto
import com.redpandaium.doflow.data.remote.dto.ProjectDto
import com.redpandaium.doflow.data.remote.dto.SavedViewDto
import com.redpandaium.doflow.data.remote.dto.SectionDto
import com.redpandaium.doflow.data.remote.dto.SyncOpDto
import com.redpandaium.doflow.data.remote.dto.SyncRequestDto
import com.redpandaium.doflow.data.remote.dto.TaskDto
import com.redpandaium.doflow.data.repository.AttachmentRepository
import com.redpandaium.doflow.data.repository.AuthRepository
import com.redpandaium.doflow.data.repository.CommentRepository
import com.redpandaium.doflow.data.repository.CustomFieldRepository
import com.redpandaium.doflow.data.repository.DebugLogRepository
import com.redpandaium.doflow.data.repository.E2eeRepository
import com.redpandaium.doflow.data.repository.LabelRepository
import com.redpandaium.doflow.data.repository.PomodoroRepository
import com.redpandaium.doflow.data.repository.ProjectRepository
import com.redpandaium.doflow.data.repository.SavedViewRepository
import com.redpandaium.doflow.data.repository.SectionRepository
import com.redpandaium.doflow.data.repository.SettingsRepository
import com.redpandaium.doflow.data.repository.SubtaskRepository
import com.redpandaium.doflow.data.repository.SyncQueueRepository
import com.redpandaium.doflow.data.repository.TaskRepository
import com.redpandaium.doflow.data.security.OpenTodoE2eeCrypto
import com.redpandaium.doflow.domain.model.AuthSession
import com.redpandaium.doflow.domain.model.BackgroundSyncLevel
import com.redpandaium.doflow.domain.model.CalendarEventItem
import com.redpandaium.doflow.domain.model.ConflictResolutionPolicy
import com.redpandaium.doflow.domain.model.ConnectionStatus
import com.redpandaium.doflow.domain.model.CustomFieldDefinitionItem
import com.redpandaium.doflow.domain.model.CustomFieldType
import com.redpandaium.doflow.domain.model.LabelItem
import com.redpandaium.doflow.domain.model.ProjectItem
import com.redpandaium.doflow.domain.model.SavedViewItem
import com.redpandaium.doflow.domain.model.SectionItem
import com.redpandaium.doflow.domain.model.SubtaskItem
import com.redpandaium.doflow.domain.model.SyncStatusState
import com.redpandaium.doflow.domain.model.SyncStrategy
import com.redpandaium.doflow.domain.model.TaskCustomFieldValueItem
import com.redpandaium.doflow.domain.model.TaskItem
import com.redpandaium.doflow.domain.model.WorkspaceInfo
import com.redpandaium.doflow.util.currentEpochMillis
import com.redpandaium.doflow.util.currentTimeZoneOffsetMinutes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.launch
import kotlin.concurrent.Volatile
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

class DeltaSyncEngine(
    private val apiClient: OpenTodoApiClient,
    private val authRepository: AuthRepository,
    private val projectRepository: ProjectRepository,
    private val taskRepository: TaskRepository,
    private val subtaskRepository: SubtaskRepository,
    private val labelRepository: LabelRepository,
    private val pomodoroRepository: PomodoroRepository,
    private val syncQueueRepository: SyncQueueRepository,
    private val settingsRepository: SettingsRepository,
    private val debugLogRepository: DebugLogRepository,
    private val sectionRepository: SectionRepository? = null,
    private val savedViewRepository: SavedViewRepository? = null,
    private val e2eeRepository: E2eeRepository? = null,
    private val customFieldRepository: CustomFieldRepository? = null,
    private val commentRepository: CommentRepository? = null,
    private val attachmentRepository: AttachmentRepository? = null
) {
    private val _syncStatus = MutableStateFlow(SyncStatusState())
    val syncStatus: StateFlow<SyncStatusState> = _syncStatus.asStateFlow()

    private val _workspaces = MutableStateFlow<List<WorkspaceInfo>>(emptyList())
    val workspaces: StateFlow<List<WorkspaceInfo>> = _workspaces.asStateFlow()

    private val _syncCompletedSignal = MutableStateFlow(0L)
    val syncCompletedSignal: StateFlow<Long> = _syncCompletedSignal.asStateFlow()

    private val _isForeground = MutableStateFlow(true)
    @Volatile
    private var sseConnected: Boolean = false
    @Volatile
    private var lastSyncAttemptMs: Long = 0L

    private val syncMutex = Mutex()
    private var loopJob: Job? = null
    private var loopScope: CoroutineScope? = null

    fun setForegroundState(isForeground: Boolean) {
        _isForeground.value = isForeground
    }

    fun requestForegroundResumeSync(minIntervalMs: Long = 15_000L) {
        val activeScope = loopScope ?: return
        val now = currentEpochMillis()
        if (now - lastSyncAttemptMs < minIntervalMs) return
        activeScope.launch {
            val settings = settingsRepository.getSettings()
            if (settings.backgroundSyncLevel != BackgroundSyncLevel.OFF && authRepository.session.value != null) {
                syncNow(forceFullResync = false)
            }
        }
    }

    fun startBackgroundLoop(scope: CoroutineScope) {
        if (loopJob?.isActive == true) return
        loopScope = scope
        loopJob = scope.launch {
            syncQueueRepository.resetInFlightMutations()
            authRepository.initialize()
            e2eeRepository?.initializeFromStore()
            _syncStatus.value = _syncStatus.value.copy(
                connectionStatus = if (authRepository.session.value != null) ConnectionStatus.CONNECTED else ConnectionStatus.DISCONNECTED,
                lastSyncedAt = settingsRepository.getLastSyncedAt(),
                serverVersion = settingsRepository.getServerVersion(),
                cursor = settingsRepository.getSyncCursor()
            )

            // Keep syncStatus clean if session signs out while background loop is running
            launch {
                authRepository.session.collect { session ->
                    if (session == null && _syncStatus.value.connectionStatus != ConnectionStatus.DISCONNECTED) {
                        _syncStatus.value = _syncStatus.value.copy(
                            connectionStatus = ConnectionStatus.DISCONNECTED,
                            lastSyncedAt = null,
                            lastError = null,
                            serverVersion = null,
                            cursor = 0L
                        )
                    }
                }
            }

            // Observe pending count continuously for UI status badge
            launch {
                syncQueueRepository.observePendingCount().collect { count ->
                    _syncStatus.value = _syncStatus.value.copy(pendingCount = count)
                }
            }

            // Real-time debounced push without cancelling in-flight syncs (coalesces rapid edits).
            // Uses a faster 150ms flush when reminder mutations are pending.
            launch {
                @OptIn(FlowPreview::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)
                combine(
                    settingsRepository.observeSettings(),
                    syncQueueRepository.observePendingActivitySignal(),
                    authRepository.session
                ) { settings, activity, session ->
                    val (pending, latestTs) = activity
                    Triple(settings.backgroundSyncLevel, if (pending > 0 && session != null) latestTs else -1L, pending)
                }
                    .distinctUntilChanged()
                    .mapLatest { (level, ts, pending) ->
                        val hasReminderOp = if (level != BackgroundSyncLevel.OFF && pending > 0) {
                            runCatching {
                                syncQueueRepository.hasPendingByEntityType("reminder")
                            }.getOrDefault(false)
                        } else {
                            false
                        }
                        Quad(level, ts, pending, hasReminderOp)
                    }
                    .debounce { q ->
                        if (q.level == BackgroundSyncLevel.OFF || q.pending <= 0) 0L
                        else if (q.hasReminderOp) 150L else 1500L
                    }
                    .collect { q ->
                        if (q.level != BackgroundSyncLevel.OFF && q.pending > 0 && authRepository.session.value != null) {
                            syncNow(forceFullResync = false)
                        }
                    }
            }

            // Real-time Server-Sent Events (/api/v1/sync/events) wake-up stream
            // BALANCED: active only while foregrounded. RESPONSIVE: stays active while minimized/tray.
            launch {
                combine(
                    settingsRepository.observeSettings(),
                    authRepository.session,
                    _isForeground
                ) { settings, session, foreground ->
                    val allowSse = when (settings.backgroundSyncLevel) {
                        BackgroundSyncLevel.OFF, BackgroundSyncLevel.BATTERY_SAVER -> false
                        BackgroundSyncLevel.BALANCED -> foreground
                        BackgroundSyncLevel.RESPONSIVE -> true
                    }
                    if (allowSse && session != null) (session to settings.backgroundSyncLevel) else null
                }
                    .distinctUntilChanged()
                    .collectLatest { active ->
                        if (active == null) {
                            sseConnected = false
                            return@collectLatest
                        }
                        val (activeSession, level) = active
                        val minBackoff = if (level == BackgroundSyncLevel.RESPONSIVE) 1_000L else 2_000L
                        val maxBackoff = if (level == BackgroundSyncLevel.RESPONSIVE) 15_000L else 30_000L
                        var backoffMs = minBackoff
                        var consecutiveUnrecovered401 = 0
                        while (true) {
                            try {
                                val deviceId = activeSession.deviceId.ifBlank { settingsRepository.getOrCreateDeviceId() }
                                sseConnected = true
                                apiClient.streamSyncEvents(
                                    serverUrl = activeSession.serverUrl,
                                    bearerToken = activeSession.bearerToken,
                                    deviceId = deviceId
                                ) { remoteCursor ->
                                    backoffMs = minBackoff
                                    consecutiveUnrecovered401 = 0
                                    if (remoteCursor > settingsRepository.getSyncCursor()) {
                                        syncNow(forceFullResync = false)
                                    }
                                }
                                backoffMs = minBackoff
                                consecutiveUnrecovered401 = 0
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: OpenTodoApiException) {
                                if (e.statusCode == 401) {
                                    val refreshed = authRepository.refreshTokenIfPossible()
                                    if (refreshed != null) {
                                        consecutiveUnrecovered401 = 0
                                        backoffMs = minBackoff
                                    } else {
                                        consecutiveUnrecovered401++
                                    }
                                }
                            } catch (_: Exception) {
                                // Stream interrupted; fall back cleanly to backoff + periodic safety loop
                            } finally {
                                sseConnected = false
                            }
                            val effectiveDelay = if (consecutiveUnrecovered401 >= 2) 15 * 60_000L else backoffMs
                            delay(effectiveDelay)
                            backoffMs = minOf(backoffMs * 2L, maxBackoff)
                        }
                    }
            }

            // Battery-aware periodic safety sync loop (reacts immediately to mode changes & system sleep/resume)
            launch {
                settingsRepository.observeSettings()
                    .map { it.backgroundSyncLevel to it.periodicSyncIntervalMinutes }
                    .distinctUntilChanged()
                    .collectLatest { (level, periodicMin) ->
                        if (level == BackgroundSyncLevel.OFF) return@collectLatest
                        while (true) {
                            val intervalMs = when (level) {
                                BackgroundSyncLevel.OFF -> return@collectLatest
                                BackgroundSyncLevel.BATTERY_SAVER -> periodicMin.coerceAtLeast(15) * 60_000L
                                BackgroundSyncLevel.BALANCED -> if (sseConnected) 5 * 60_000L else 45_000L
                                BackgroundSyncLevel.RESPONSIVE -> if (sseConnected) 2 * 60_000L else 20_000L
                            }
                            if (authRepository.session.value != null && (_isForeground.value || level == BackgroundSyncLevel.RESPONSIVE)) {
                                syncNow(forceFullResync = false)
                            }
                            val beforeSleep = currentEpochMillis()
                            delay(intervalMs)
                            val elapsed = currentEpochMillis() - beforeSleep
                            if (elapsed > intervalMs + 120_000L && authRepository.session.value != null) {
                                // Detected system sleep/resume jump — trigger immediate catch-up sync
                                syncNow(forceFullResync = false)
                            }
                        }
                    }
            }
        }
    }

    private data class Quad(
        val level: BackgroundSyncLevel,
        val latestTs: Long,
        val pending: Int,
        val hasReminderOp: Boolean
    )

    fun observeStuckSyncItems() = syncQueueRepository.observeStuckOrRejectedMutations()

    suspend fun retryStuckSyncItems(): Boolean {
        syncQueueRepository.retryAllStuckOrRejected()
        return syncNow(forceFullResync = false)
    }

    suspend fun discardStuckSyncItems(): Boolean {
        taskRepository.runInWriteTransaction {
            val taskIds = syncQueueRepository.selectStuckTaskIdsInTx()
            syncQueueRepository.discardAllStuckOrRejectedInTx()
            taskIds.forEach { taskRepository.markTaskSyncedInTx(it) }
        }
        return syncNow(forceFullResync = false, reconcileSnapshot = true)
    }

    fun resetAfterSignOut(clearedCache: Boolean) {
        if (clearedCache) {
            _workspaces.value = emptyList()
        }
        _syncStatus.value = SyncStatusState(
            connectionStatus = ConnectionStatus.DISCONNECTED,
            lastSyncedAt = null,
            lastError = null,
            serverVersion = null,
            pendingCount = if (clearedCache) 0 else _syncStatus.value.pendingCount,
            cursor = 0L
        )
    }

    suspend fun syncNow(
        forceFullResync: Boolean = false,
        reconcileSnapshot: Boolean = false
    ): Boolean = syncMutex.withLock {
        var session = authRepository.session.value ?: run {
            _syncStatus.value = _syncStatus.value.copy(
                connectionStatus = ConnectionStatus.DISCONNECTED,
                lastError = null
            )
            return@withLock false
        }

        val recoveringFromOffline = _syncStatus.value.connectionStatus == ConnectionStatus.OFFLINE ||
            _syncStatus.value.connectionStatus == ConnectionStatus.ERROR

        _syncStatus.value = _syncStatus.value.copy(
            connectionStatus = ConnectionStatus.SYNCING,
            lastError = null
        )
        lastSyncAttemptMs = currentEpochMillis()

        return try {
            executeSyncWithSession(session, forceFullResync, reconcileSnapshot, recoveringFromOffline)
        } catch (e: CancellationException) {
            withContext(NonCancellable) {
                syncQueueRepository.resetInFlightMutations()
            }
            throw e
        } catch (e: OpenTodoApiException) {
            if (e.statusCode == 401) {
                val refreshed = authRepository.refreshTokenIfPossible()
                if (refreshed != null) {
                    session = refreshed
                    return runCatching {
                        executeSyncWithSession(session, forceFullResync, reconcileSnapshot, recoveringFromOffline)
                    }.getOrElse { retryErr ->
                        if (retryErr is CancellationException) throw retryErr
                        handleSyncFailure(retryErr)
                        false
                    }
                }
            }
            handleSyncFailure(e)
            false
        } catch (e: Exception) {
            handleSyncFailure(e)
            false
        }
    }

    private suspend fun executeSyncWithSession(
        session: AuthSession,
        forceFullResync: Boolean,
        reconcileSnapshot: Boolean = false,
        forceFlushBackoff: Boolean = false
    ): Boolean {
        val settings = settingsRepository.getSettings()
        val policy = settings.conflictPolicy
        val deviceId = session.deviceId.ifBlank { settingsRepository.getOrCreateDeviceId() }

        if (forceFullResync) {
            settingsRepository.resetSyncState()
        }

        e2eeRepository?.refreshServerKeyRecord(session.serverUrl, session.bearerToken)

        val currentCursor = settingsRepository.getSyncCursor()
        val wasZeroCursor = forceFullResync || currentCursor == 0L
        val needsRepairV3 = !settingsRepository.isSyncRepairV3Done()
        val didInitialSnapshot = wasZeroCursor || needsRepairV3 || reconcileSnapshot

        // 1. Push pending time entries (Pomodoro sessions) BEFORE pulling any server snapshot
        val pendingAll = syncQueueRepository.getPendingMutations(
            nowMillis = if (forceFullResync || reconcileSnapshot || forceFlushBackoff) Long.MAX_VALUE else currentEpochMillis()
        )
        val timeEntries = pendingAll.filter { it.operation_kind == "TIME_ENTRY" }
        for (entry in timeEntries) {
            syncQueueRepository.markInFlight(entry.id)
            runCatching {
                val jsonObj = HttpClientFactory.json.parseToJsonElement(entry.payload_json).jsonObject
                val dto = CreateTimeEntryRequestDto(
                    taskId = jsonObj["taskId"]?.jsonPrimitive?.contentOrNull,
                    startedAt = jsonObj["startedAt"]?.jsonPrimitive?.longOrNull ?: entry.client_timestamp,
                    endedAt = jsonObj["endedAt"]?.jsonPrimitive?.longOrNull ?: entry.client_timestamp,
                    note = jsonObj["note"]?.jsonPrimitive?.contentOrNull
                )
                val created = apiClient.createTimeEntry(session.serverUrl, session.bearerToken, dto)
                pomodoroRepository.markSynced(entry.entity_id, created.id.takeIf { it.isNotBlank() })
                syncQueueRepository.markSucceeded(entry.id)
            }.onFailure { err ->
                if (err is CancellationException) throw err
                recordQueuedMutationFailure(entry.id, entry.retry_count, err, "Time entry sync failed")
            }
        }

        // 1b. Push queued offline comment & attachment mutations
        pendingAll.filter {
            it.operation_kind in setOf("COMMENT_CREATE", "COMMENT_DELETE", "ATTACHMENT_LINK", "ATTACHMENT_DELETE")
        }.forEach { entry ->
            syncQueueRepository.markInFlight(entry.id)
            runCatching {
                when (entry.operation_kind) {
                    "COMMENT_CREATE" -> {
                        val obj = HttpClientFactory.json.parseToJsonElement(entry.payload_json).jsonObject
                        val taskId = obj["taskId"]?.jsonPrimitive?.contentOrNull.orEmpty()
                        val body = obj["body"]?.jsonPrimitive?.contentOrNull.orEmpty()
                        val parentId = obj["parentId"]?.jsonPrimitive?.contentOrNull
                        commentRepository?.pushQueuedCommentCreate(entry.entity_id, taskId, body, parentId)
                    }
                    "COMMENT_DELETE" -> commentRepository?.pushQueuedCommentDelete(entry.entity_id)
                    "ATTACHMENT_LINK" -> {
                        val obj = HttpClientFactory.json.parseToJsonElement(entry.payload_json).jsonObject
                        val taskId = obj["taskId"]?.jsonPrimitive?.contentOrNull.orEmpty()
                        val name = obj["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
                        val url = obj["url"]?.jsonPrimitive?.contentOrNull.orEmpty()
                        attachmentRepository?.pushQueuedLinkAttachment(entry.entity_id, taskId, name, url)
                    }
                    "ATTACHMENT_DELETE" -> attachmentRepository?.pushQueuedAttachmentDelete(entry.entity_id)
                }
                syncQueueRepository.markSucceeded(entry.id)
            }.onFailure { err ->
                if (err is CancellationException) throw err
                recordQueuedMutationFailure(entry.id, entry.retry_count, err, "Queued sync item failed")
            }
        }

        // 2. Push CRDT ops in batches (within OpenTodo 1,000 op limit) & pull remote delta ops via /api/v1/sync
        val crdtPending = pendingAll.filter { it.operation_kind == "CRDT_OP" }
        val outboundChunks = if (crdtPending.isEmpty()) emptyList() else crdtPending.chunked(500)

        var cursor = settingsRepository.getSyncCursor()
        var chunkIdx = 0
        var hasMore = true
        var backfillAck: Long? = null
        var needsSnapshotReconcile = false
        var lastGeneration = settingsRepository.getSyncGeneration()
        var totalPushed = 0
        val deferredDeltaOps = mutableListOf<SyncOpDto>()
        val deferredPurgedRefs = mutableListOf<JsonElement>()
        val pushedEntityKeys = hashSetOf<Pair<String, String>>()

        while (chunkIdx < outboundChunks.size || hasMore) {
            val batchRows = if (chunkIdx < outboundChunks.size) outboundChunks[chunkIdx++] else emptyList()
            val batchOps = batchRows.map { row ->
                val opTs = row.client_timestamp.coerceIn(1L, OpenTodoE2eeCrypto.MAX_STAMP)
                val rawElement = runCatching {
                    HttpClientFactory.json.parseToJsonElement(row.payload_json)
                }.getOrDefault(JsonPrimitive(row.payload_json))
                val valueElement = sealOutboundValueIfNeeded(
                    entity = row.entity_type,
                    entityId = row.entity_id,
                    field = row.field_name,
                    rawElement = rawElement,
                    stamp = opTs
                )
                SyncOpDto(
                    id = row.op_id,
                    entity = row.entity_type,
                    entityId = row.entity_id,
                    field = row.field_name,
                    value = valueElement,
                    ts = opTs,
                    device = deviceId
                )
            }
            batchRows.forEach { syncQueueRepository.markInFlight(it.id) }

            val response = apiClient.sync(
                serverUrl = session.serverUrl,
                bearerToken = session.bearerToken,
                request = SyncRequestDto(
                    cursor = cursor,
                    device = deviceId,
                    ops = batchOps,
                    backfillAck = backfillAck,
                    tzOffset = currentTimeZoneOffsetMinutes()
                )
            )
            if (batchRows.isNotEmpty()) {
                totalPushed += batchRows.size
                val rejectedByOpId = response.rejected.mapNotNull { rej ->
                    val obj = rej as? JsonObject ?: return@mapNotNull null
                    val opId = obj["id"]?.asStr() ?: return@mapNotNull null
                    val reason = obj["reason"]?.asStr() ?: "rejected"
                    val detail = obj["detail"]?.asStr()
                    val retryable = reason == "unknown_field" ||
                        reason == "ciphertext_outdated" ||
                        (reason == "invalid_op" && detail == "stamp_mismatch")
                    val label = if (!detail.isNullOrBlank()) "$reason:$detail" else reason
                    opId to (retryable to label)
                }.toMap()
                if (response.rejected.isNotEmpty()) {
                    debugLogRepository.log("WARN", "Sync", "Server rejected ${response.rejected.size} op(s): ${response.rejected.take(3)}")
                }
                batchRows.forEach { row ->
                    val rejection = rejectedByOpId[row.op_id]
                    if (rejection != null) {
                        val (retryable, reasonLabel) = rejection
                        if (retryable) {
                            if (reasonLabel == "ciphertext_outdated" || reasonLabel == "invalid_op:stamp_mismatch") {
                                debugLogRepository.log(
                                    "WARN",
                                    "Sync",
                                    "Op ${row.op_id} (${row.entity_type}.${row.field_name}) rejected with $reasonLabel; retrying with enc:v2"
                                )
                            }
                            syncQueueRepository.incrementRetry(row.id, row.retry_count, reasonLabel)
                        } else {
                            // Never silently discard rejected mutations or clear sync_dirty
                            debugLogRepository.log(
                                "ERROR",
                                "Sync",
                                "Op ${row.op_id} (${row.entity_type}.${row.field_name}) permanently rejected with $reasonLabel; preserving local data"
                            )
                            syncQueueRepository.markRejected(row.id, reasonLabel)
                        }
                    } else {
                        pushedEntityKeys.add(row.entity_type to row.entity_id)
                        syncQueueRepository.markSucceeded(row.id)
                        if (row.entity_type == "task") {
                            taskRepository.markTaskSynced(row.entity_id)
                        }
                    }
                }
            }

            if (response.generation != null && lastGeneration != null && response.generation != lastGeneration) {
                needsSnapshotReconcile = true
            }
            if (didInitialSnapshot) {
                // Defer delta ops and purges until after bootstrapSnapshot so snapshots never
                // overwrite newer deltas or resurrect purged entities, and partial subtask ops
                // always find their parent task row already hydrated.
                deferredDeltaOps += response.ops
                deferredPurgedRefs += response.purged
            } else {
                if (applyIncomingSyncOps(response.ops, policy)) {
                    needsSnapshotReconcile = true
                }
                if (response.purged.isNotEmpty()) {
                    applyPurgedEntities(response.purged)
                }
            }
            cursor = response.cursor
            lastGeneration = response.generation ?: lastGeneration
            backfillAck = response.backfillSeq
            hasMore = response.hasMore || response.backfillSeq != null
        }

        if (didInitialSnapshot) {
            bootstrapSnapshot(session, policy, pushedEntityKeys)
            if (needsRepairV3) settingsRepository.markSyncRepairV3Done()
            if (deferredDeltaOps.isNotEmpty()) {
                applyIncomingSyncOps(deferredDeltaOps, policy)
            }
            if (deferredPurgedRefs.isNotEmpty()) {
                applyPurgedEntities(deferredPurgedRefs)
            }
        } else if (needsSnapshotReconcile) {
            runCatching { bootstrapSnapshot(session, policy, pushedEntityKeys) }
        }

        val now = currentEpochMillis()
        val serverVersion = runCatching { apiClient.getHealth(session.serverUrl).version }.getOrNull()
            ?: settingsRepository.getServerVersion()
        settingsRepository.saveSyncCursor(cursor, lastGeneration, serverVersion, now)

        _syncStatus.value = _syncStatus.value.copy(
            connectionStatus = ConnectionStatus.CONNECTED,
            lastSyncedAt = now,
            lastError = null,
            serverVersion = serverVersion,
            cursor = cursor
        )
        _syncCompletedSignal.value = now
        debugLogRepository.log("INFO", "Sync", "Delta sync complete (cursor=$cursor, pushed=$totalPushed)")
        return true
    }

    private suspend fun bootstrapSnapshot(
        session: AuthSession,
        policy: ConflictResolutionPolicy,
        justPushedKeys: Set<Pair<String, String>> = emptySet()
    ) {
        val projects = apiClient.fetchProjects(session.serverUrl, session.bearerToken).projects
        val labels = apiClient.fetchLabels(session.serverUrl, session.bearerToken).labels
        val tasks = apiClient.fetchTasks(session.serverUrl, session.bearerToken, includeDeleted = true).tasks
        val remindersResult = runCatching { apiClient.fetchReminders(session.serverUrl, session.bearerToken).reminders }
        val sectionsResult = if (sectionRepository != null) {
            runCatching { apiClient.fetchSections(session.serverUrl, session.bearerToken).sections }
        } else null
        val viewsResult = if (savedViewRepository != null) {
            runCatching { apiClient.fetchViews(session.serverUrl, session.bearerToken).views }
        } else null
        val fieldsResult = if (customFieldRepository != null) {
            runCatching { apiClient.fetchFields(session.serverUrl, session.bearerToken).fields }
        } else null
        runCatching { apiClient.fetchWorkspaces(session.serverUrl, session.bearerToken).workspaces }
            .onSuccess { wsList ->
                _workspaces.value = wsList.map { ws ->
                    WorkspaceInfo(
                        id = ws.id,
                        name = ws.name,
                        colorHex = ws.color.ifBlank { "#3B82F6" },
                        isDefault = ws.default
                    )
                }
            }

        val sections = sectionsResult?.getOrDefault(emptyList()).orEmpty()
        val views = viewsResult?.getOrDefault(emptyList()).orEmpty()
        val fields = fieldsResult?.getOrDefault(emptyList()).orEmpty()

        val byId = tasks.associateBy { it.id }
        val rootTasks = tasks.filter { it.parentId == null }
        val subtasks = tasks.filter { it.parentId != null }

        val justPushedProjectIds = justPushedKeys.mapNotNullTo(HashSet()) { if (it.first == "project") it.second else null }
        val justPushedTaskIds = justPushedKeys.mapNotNullTo(HashSet()) { if (it.first == "task") it.second else null }
        val justPushedLabelIds = justPushedKeys.mapNotNullTo(HashSet()) { if (it.first == "label") it.second else null }

        taskRepository.runInWriteTransaction {
            for (p in projects) {
                if (p.id !in justPushedProjectIds) {
                    projectRepository.applyRemoteProjectInTx(p.toDecryptedDomain(), policy, authoritativeSnapshot = true)
                }
            }
            for (l in labels) {
                if (l.id !in justPushedLabelIds) {
                    labelRepository.applyRemoteLabelInTx(l.toDecryptedDomain())
                }
            }
            for (sec in sections) {
                sectionRepository?.applyRemoteSectionInTx(sec.toDecryptedDomain())
            }
            for (v in views) {
                savedViewRepository?.applyRemoteViewInTx(v.toDecryptedDomain())
            }
            for (cf in fields) {
                customFieldRepository?.applyRemoteFieldInTx(cf.toDecryptedDomain())
            }
            for (t in rootTasks) {
                if (t.id in justPushedTaskIds) continue
                val hasPending = syncQueueRepository.hasQueuedForEntityInTx("task", t.id)
                if (!hasPending) {
                    subtaskRepository.removeSubtaskRowInTx(t.id)
                }
                taskRepository.applyRemoteTaskInTx(t.toDecryptedDomain(), policy, authoritativeSnapshot = true)
                labelRepository.replaceTaskLabelsFromRemoteInTx(t.id, t.labels)
            }
            for (s in subtasks) {
                if (s.id in justPushedTaskIds) continue
                // Resolve multi-level subtask trees up to the root task so nested subtasks never get orphaned
                var rootParentId = s.parentId!!
                val visited = hashSetOf(s.id)
                while (byId[rootParentId]?.parentId != null && visited.add(rootParentId)) {
                    rootParentId = byId[rootParentId]!!.parentId!!
                }
                val hasPending = syncQueueRepository.hasQueuedForEntityInTx("task", s.id)
                val localTaskDirty = taskRepository.getTaskByIdIncludeDeletedInTx(s.id)?.syncDirty == true
                if (!hasPending && !localTaskDirty) {
                    taskRepository.removeTaskRowInTx(s.id)
                }
                subtaskRepository.upsertRemoteSubtaskInTx(
                    SubtaskItem(
                        id = s.id,
                        taskId = rootParentId,
                        title = decrypt("task", s.id, "title", s.title),
                        isCompleted = s.completedAt != null,
                        completedAt = s.completedAt,
                        position = s.position,
                        createdAt = s.createdAt,
                        updatedAt = s.completedAt ?: s.createdAt,
                        deletedAt = s.deletedAt
                    )
                )
            }

            // Prune purged or stale-account local items that are not pending upload or just pushed
            projectRepository.reconcileAbsentProjectsInTx(projects.mapTo(HashSet()) { it.id } + justPushedProjectIds)
            labelRepository.reconcileAbsentLabelsInTx(labels.mapTo(HashSet()) { it.id } + justPushedLabelIds)
            taskRepository.reconcileAbsentTasksInTx(rootTasks.mapTo(HashSet()) { it.id } + justPushedTaskIds)
            subtaskRepository.reconcileAbsentSubtasksInTx(subtasks.mapTo(HashSet()) { it.id } + justPushedTaskIds)
            if (sectionsResult?.isSuccess == true) {
                sectionRepository?.reconcileAbsentSectionsInTx(sections.mapTo(HashSet()) { it.id })
            }
            if (viewsResult?.isSuccess == true) {
                savedViewRepository?.reconcileAbsentViewsInTx(views.mapTo(HashSet()) { it.id })
            }
            if (fieldsResult?.isSuccess == true) {
                customFieldRepository?.reconcileAbsentFieldsInTx(fields.mapTo(HashSet()) { it.id })
            }
            if (remindersResult.isSuccess) {
                taskRepository.applyRemoteRemindersInTx(remindersResult.getOrDefault(emptyList()))
            }
        }
    }

    private suspend fun applyPurgedEntities(purgedRefs: List<JsonElement>) {
        if (purgedRefs.isEmpty()) return
        taskRepository.runInWriteTransaction {
            for (elem in purgedRefs) {
                val obj = elem as? JsonObject
                if (obj != null) {
                    val entity = obj["entity"]?.asStr() ?: continue
                    val entityId = obj["entityId"]?.asStr() ?: continue
                    when (entity) {
                        "task" -> {
                            taskRepository.purgeTaskInTx(entityId)
                            subtaskRepository.purgeSubtaskInTx(entityId)
                        }
                        "project" -> projectRepository.purgeProjectInTx(entityId)
                        "label" -> labelRepository.purgeLabelInTx(entityId)
                        "section" -> sectionRepository?.purgeSectionInTx(entityId)
                        "view" -> savedViewRepository?.purgeViewInTx(entityId)
                        "field" -> customFieldRepository?.purgeFieldInTx(entityId)
                        "reminder" -> taskRepository.purgeReminderInTx(entityId)
                    }
                } else {
                    val legacyId = elem.asStr() ?: continue
                    taskRepository.purgeTaskInTx(legacyId)
                    subtaskRepository.purgeSubtaskInTx(legacyId)
                    projectRepository.purgeProjectInTx(legacyId)
                    labelRepository.purgeLabelInTx(legacyId)
                    sectionRepository?.purgeSectionInTx(legacyId)
                    savedViewRepository?.purgeViewInTx(legacyId)
                    customFieldRepository?.purgeFieldInTx(legacyId)
                    taskRepository.purgeReminderInTx(legacyId)
                }
            }
        }
    }

    private suspend fun applyIncomingSyncOps(ops: List<SyncOpDto>, policy: ConflictResolutionPolicy): Boolean {
        if (ops.isEmpty()) return false
        var needsSnapshotReconcile = false
        val grouped = ops.groupBy { it.entity to it.entityId }
        taskRepository.runInWriteTransaction {
            for ((key, entityOps) in grouped) {
                val (entity, entityId) = key
                val maxTs = entityOps.maxOf { it.ts }
                val opByField = entityOps.sortedBy { it.ts }.associateBy { it.field }
                val fields = opByField.mapValues { it.value.value }
                fun dec(field: String, raw: String): String =
                    decrypt(entity, entityId, field, raw, opByField[field]?.ts)

                when (entity) {
                    "project" -> {
                        val existing = projectRepository.getProjectByIdIncludeDeletedInTx(entityId)
                        val incomingName = fields["name"]?.asStr()?.let { dec("name", it) }
                        val deletedAt = if ("deleted_at" in fields) fields["deleted_at"]?.asLongOrNull(null) else existing?.deletedAt
                        if (existing == null && incomingName == null && deletedAt == null) {
                            needsSnapshotReconcile = true
                        }
                        val updated = ProjectItem(
                            id = entityId,
                            name = incomingName ?: existing?.name ?: "Untitled List",
                            description = fields["description"]?.asStr()?.let { dec("description", it) } ?: existing?.description ?: "",
                            colorHex = fields["color"]?.asStr() ?: existing?.colorHex ?: "#2564CF",
                            iconName = if ("icon" in fields) {
                                fields["icon"]?.asStrOrNull(null)?.takeIf { it.isNotBlank() } ?: "dot"
                            } else {
                                existing?.iconName ?: "dot"
                            },
                            position = fields["position"]?.asDouble() ?: existing?.position ?: maxTs.toDouble(),
                            archived = fields["archived"]?.asBool() ?: existing?.archived ?: false,
                            parentId = if ("parent_id" in fields) fields["parent_id"]?.asStrOrNull(null) else existing?.parentId,
                            createdAt = fields["created_at"]?.asLong() ?: existing?.createdAt ?: maxTs,
                            updatedAt = maxTs,
                            deletedAt = if ("deleted_at" in fields) fields["deleted_at"]?.asLongOrNull(null) else existing?.deletedAt
                        )
                        projectRepository.applyRemoteProjectInTx(updated, policy)
                    }
                    "section" -> {
                        val repo = sectionRepository ?: continue
                        val existing = repo.getSectionByIdIncludeDeletedInTx(entityId)
                        val projectId = fields["project_id"]?.asStrOrNull(null) ?: existing?.projectId ?: continue
                        val updated = SectionItem(
                            id = entityId,
                            projectId = projectId,
                            name = fields["name"]?.asStr()?.let { dec("name", it) } ?: existing?.name ?: "Section",
                            iconName = if ("icon" in fields) fields["icon"]?.asStrOrNull(null) else existing?.iconName,
                            colorHex = if ("color" in fields) fields["color"]?.asStrOrNull(null) else existing?.colorHex,
                            aisle = if ("aisle" in fields) fields["aisle"]?.asStrOrNull(null) else existing?.aisle,
                            flowMode = fields["flow_mode"]?.asStr() ?: existing?.flowMode ?: "",
                            position = fields["position"]?.asDouble() ?: existing?.position ?: maxTs.toDouble(),
                            createdAt = fields["created_at"]?.asLong() ?: existing?.createdAt ?: maxTs,
                            updatedAt = maxTs,
                            deletedAt = if ("deleted_at" in fields) fields["deleted_at"]?.asLongOrNull(null) else existing?.deletedAt
                        )
                        repo.applyRemoteSectionInTx(updated)
                    }
                    "view" -> {
                        val repo = savedViewRepository ?: continue
                        val existing = repo.getViewByIdInTx(entityId)
                        val updated = SavedViewItem(
                            id = entityId,
                            name = fields["name"]?.asStr()?.let { dec("name", it) } ?: existing?.name ?: "View",
                            query = fields["query"]?.asStr()?.let { dec("query", it) } ?: existing?.query ?: "",
                            kind = fields["kind"]?.asStr() ?: existing?.kind ?: "list",
                            iconName = if ("icon" in fields) fields["icon"]?.asStrOrNull(null) else existing?.iconName,
                            colorHex = fields["color"]?.asStr()?.takeIf { it.isNotBlank() } ?: existing?.colorHex ?: "#2564CF",
                            layout = fields["layout"]?.asStr() ?: existing?.layout ?: "list",
                            groupBy = fields["group_by"]?.asStr() ?: existing?.groupBy ?: "none",
                            sortBy = fields["sort_by"]?.asStr() ?: existing?.sortBy ?: "default",
                            sortDir = fields["sort_dir"]?.asStr() ?: existing?.sortDir ?: "asc",
                            showCompleted = fields["show_completed"]?.asBool() ?: existing?.showCompleted ?: false,
                            pinned = fields["pinned"]?.asBool() ?: existing?.pinned ?: false,
                            position = fields["position"]?.asDouble() ?: existing?.position ?: maxTs.toDouble(),
                            createdAt = fields["created_at"]?.asLong() ?: existing?.createdAt ?: maxTs,
                            updatedAt = maxTs,
                            deletedAt = if ("deleted_at" in fields) fields["deleted_at"]?.asLongOrNull(null) else existing?.deletedAt
                        )
                        repo.applyRemoteViewInTx(updated)
                    }
                    "label" -> {
                        val label = LabelItem(
                            id = entityId,
                            name = fields["name"]?.asStr()?.let { dec("name", it) } ?: "Label",
                            colorHex = fields["color"]?.asStr() ?: "#64748B",
                            position = fields["position"]?.asDouble() ?: maxTs.toDouble(),
                            createdAt = fields["created_at"]?.asLong() ?: maxTs,
                            updatedAt = maxTs,
                            deletedAt = fields["deleted_at"]?.asLongOrNull(null)
                        )
                        labelRepository.applyRemoteLabelInTx(label)
                    }
                    "reminder" -> {
                        val existingTaskByRem = taskRepository.getTaskByReminderIdInTx(entityId)
                        val taskId = fields["task_id"]?.asStrOrNull(null) ?: existingTaskByRem?.id
                        val kind = fields["kind"]?.asStr() ?: "absolute"
                        val fireAt = if ("fire_at" in fields) fields["fire_at"]?.asLongOrNull(null) else null
                        val offsetMinutes = if ("offset_minutes" in fields) fields["offset_minutes"]?.asIntOrNull() else null
                        val dismissedAt = if ("dismissed_at" in fields) fields["dismissed_at"]?.asLongOrNull(null) else null
                        val deletedAt = if ("deleted_at" in fields) fields["deleted_at"]?.asLongOrNull(null) else null
                        taskRepository.applyRemoteReminderOpInTx(
                            reminderId = entityId,
                            taskId = taskId,
                            kind = kind,
                            fireAt = fireAt,
                            offsetMinutes = offsetMinutes,
                            dismissedAt = dismissedAt,
                            deletedAt = deletedAt,
                            ts = maxTs
                        )
                    }
                    "field" -> {
                        val cfRepo = customFieldRepository ?: continue
                        val existing = cfRepo.getFieldByIdIncludeDeletedInTx(entityId)
                        val updated = CustomFieldDefinitionItem(
                            id = entityId,
                            projectId = fields["project_id"]?.asStrOrNull("") ?: existing?.projectId ?: "",
                            workspaceId = if ("workspace_id" in fields) fields["workspace_id"]?.asStrOrNull(null) else existing?.workspaceId,
                            name = fields["name"]?.asStr()?.let { dec("name", it) } ?: existing?.name ?: "Field",
                            type = CustomFieldType.fromWire(fields["type"]?.asStr() ?: existing?.type?.wireName),
                            optionsText = fields["options"]?.asStr()?.let { dec("options", it) } ?: existing?.optionsText ?: "",
                            position = fields["position"]?.asDouble() ?: existing?.position ?: maxTs.toDouble(),
                            createdAt = fields["created_at"]?.asLong() ?: existing?.createdAt ?: maxTs,
                            updatedAt = maxTs,
                            deletedAt = if ("deleted_at" in fields) fields["deleted_at"]?.asLongOrNull(null) else existing?.deletedAt
                        )
                        cfRepo.applyRemoteFieldInTx(updated)
                    }
                    "task" -> {
                        val existingSubtask = subtaskRepository.getSubtaskByIdIncludeDeletedInTx(entityId)
                        val existingTask = taskRepository.getTaskByIdIncludeDeletedInTx(entityId)
                        val hasParentKey = "parent_id" in fields
                        val incomingParentId = fields["parent_id"]?.asStrOrNull(null)

                        val treatAsSubtask = when {
                            hasParentKey && incomingParentId != null -> true
                            hasParentKey && incomingParentId == null -> false
                            existingSubtask != null -> true
                            else -> false
                        }

                        if (treatAsSubtask) {
                            val rawParentId = incomingParentId ?: existingSubtask?.taskId ?: continue
                            // Flatten nested subtask trees if parent is itself a subtask
                            val parentSubtask = subtaskRepository.getSubtaskByIdIncludeDeletedInTx(rawParentId)
                            val resolvedParentId = parentSubtask?.taskId ?: rawParentId

                            val completedAt = if ("completed_at" in fields) {
                                fields["completed_at"]?.asLongOrNull(null)
                            } else {
                                existingSubtask?.completedAt ?: existingTask?.completedAt
                            }
                            val deletedAt = if ("deleted_at" in fields) {
                                fields["deleted_at"]?.asLongOrNull(null)
                            } else {
                                existingSubtask?.deletedAt ?: existingTask?.deletedAt
                            }
                            val hasPending = syncQueueRepository.hasQueuedForEntityInTx("task", entityId)
                            if (existingTask != null && !hasPending && !existingTask.syncDirty) {
                                taskRepository.removeTaskRowInTx(entityId)
                            }
                            subtaskRepository.upsertRemoteSubtaskInTx(
                                SubtaskItem(
                                    id = entityId,
                                    taskId = resolvedParentId,
                                    title = fields["title"]?.asStr()?.let { dec("title", it) } ?: existingSubtask?.title ?: existingTask?.title ?: "Step",
                                    isCompleted = completedAt != null,
                                    completedAt = completedAt,
                                    position = fields["position"]?.asDouble() ?: existingSubtask?.position ?: existingTask?.position ?: maxTs.toDouble(),
                                    createdAt = fields["created_at"]?.asLong() ?: existingSubtask?.createdAt ?: existingTask?.createdAt ?: maxTs,
                                    updatedAt = maxTs,
                                    deletedAt = deletedAt
                                )
                            )
                        } else {
                            if (existingSubtask != null && !syncQueueRepository.hasQueuedForEntityInTx("task", entityId)) {
                                subtaskRepository.removeSubtaskRowInTx(entityId)
                            }
                            val hasDue = "due" in fields
                            val dueElement = fields["due"]
                            val dueObj = dueElement as? JsonObject
                            val dueDate = when {
                                !hasDue -> existingTask?.dueDate
                                dueElement is JsonNull -> null
                                else -> dueObj?.get("date")?.asStr()
                            }
                            val dueTime = when {
                                !hasDue -> existingTask?.dueTime
                                dueElement is JsonNull -> null
                                else -> dueObj?.get("time")?.asStr()
                            }
                            val dueTz = when {
                                !hasDue -> existingTask?.dueTz
                                dueElement is JsonNull -> null
                                else -> dueObj?.get("tz")?.asStr()
                            }

                            val priority = if ("priority" in fields) {
                                fields["priority"]?.asInt() ?: 4
                            } else {
                                existingTask?.priority ?: 4
                            }
                            val completedAt = if ("completed_at" in fields) {
                                fields["completed_at"]?.asLongOrNull(null)
                            } else {
                                existingTask?.completedAt ?: existingSubtask?.completedAt
                            }

                            val incomingTitle = fields["title"]?.asStr()?.let { dec("title", it) }
                            val deletedAt = if ("deleted_at" in fields) fields["deleted_at"]?.asLongOrNull(null) else existingTask?.deletedAt
                            if (existingTask == null && existingSubtask == null && incomingTitle == null && deletedAt == null) {
                                needsSnapshotReconcile = true
                            }
                            val task = TaskItem(
                                id = entityId,
                                projectId = if ("project_id" in fields) fields["project_id"]?.asStrOrNull(null) else existingTask?.projectId,
                                sectionId = if ("section_id" in fields) fields["section_id"]?.asStrOrNull(null) else existingTask?.sectionId,
                                title = incomingTitle ?: existingTask?.title ?: existingSubtask?.title ?: "Task",
                                description = fields["description"]?.asStr()?.let { dec("description", it) } ?: existingTask?.description ?: "",
                                priority = priority,
                                isImportant = priority <= 2 || (existingTask?.isImportant == true && "priority" !in fields),
                                dueDate = dueDate,
                                dueTime = dueTime,
                                dueTz = dueTz,
                                startDate = if ("start" in fields) fields["start"]?.asStrOrNull(null) else existingTask?.startDate,
                                deadline = if ("deadline" in fields) fields["deadline"]?.asStrOrNull(null) else existingTask?.deadline,
                                recurrence = if ("recurrence" in fields) fields["recurrence"]?.asStrOrNull(null) else existingTask?.recurrence,
                                assigneeId = if ("assignee_id" in fields) fields["assignee_id"]?.asStrOrNull(null) else existingTask?.assigneeId,
                                estimateMinutes = if ("estimate_minutes" in fields) fields["estimate_minutes"]?.asIntOrNull() else existingTask?.estimateMinutes,
                                position = fields["position"]?.asDouble() ?: existingTask?.position ?: existingSubtask?.position ?: maxTs.toDouble(),
                                completedAt = completedAt,
                                completedBy = if ("completed_by" in fields) fields["completed_by"]?.asStrOrNull(null) else existingTask?.completedBy,
                                createdAt = fields["created_at"]?.asLong() ?: existingTask?.createdAt ?: existingSubtask?.createdAt ?: maxTs,
                                updatedAt = maxTs,
                                deletedAt = deletedAt
                            )
                            taskRepository.applyRemoteTaskInTx(task, policy)
                            val labelIds = (fields["labels"] as? JsonArray)?.mapNotNull { it.asStr() }
                            if (labelIds != null) {
                                labelRepository.replaceTaskLabelsFromRemoteInTx(entityId, labelIds)
                            }
                            val cfRepo = customFieldRepository
                            if (cfRepo != null) {
                                fields.filterKeys { it.startsWith("fields.") }.forEach { (fieldKey, elem) ->
                                    val fieldId = fieldKey.removePrefix("fields.")
                                    val decodedValue = when {
                                        elem is JsonNull -> ""
                                        elem is JsonPrimitive && elem.isString -> dec(fieldKey, elem.content)
                                        elem is JsonPrimitive -> elem.content
                                        else -> elem.toString()
                                    }
                                    cfRepo.applyRemoteTaskFieldValueInTx(
                                        TaskCustomFieldValueItem(
                                            taskId = entityId,
                                            fieldId = fieldId,
                                            value = decodedValue,
                                            updatedAt = opByField[fieldKey]?.ts ?: maxTs
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        return needsSnapshotReconcile
    }

    private fun decrypt(
        entity: String,
        entityId: String,
        field: String,
        value: String,
        opTimestamp: Long? = null
    ): String {
        val repo = e2eeRepository
        if (repo != null) {
            return repo.decryptField(entity, entityId, field, value, opTimestamp)
        }
        return if (OpenTodoE2eeCrypto.isCiphertext(value)) OpenTodoE2eeCrypto.PLACEHOLDER else value
    }

    private fun sealOutboundValueIfNeeded(
        entity: String,
        entityId: String,
        field: String,
        rawElement: JsonElement,
        stamp: Long
    ): JsonElement {
        val repo = e2eeRepository ?: return rawElement
        val prim = rawElement as? JsonPrimitive ?: return rawElement
        if (!prim.isString) return rawElement
        val rawStr = prim.contentOrNull ?: return rawElement
        if (OpenTodoE2eeCrypto.isCiphertext(rawStr)) return rawElement
        val isShared = if (entity == "project") {
            projectRepository.getProjectByIdIncludeDeletedInTx(entityId)?.workspaceId != null
        } else {
            false
        }
        val sealed = repo.sealOutboundFieldIfNeeded(entity, entityId, field, rawStr, stamp, isShared)
        return if (sealed == rawStr) rawElement else JsonPrimitive(sealed)
    }

    suspend fun fetchCalendarEvents(): List<CalendarEventItem> {
        val session = authRepository.session.value ?: return emptyList()
        return runCatching {
            apiClient.fetchCalendarEvents(session.serverUrl, session.bearerToken).events.map { e ->
                CalendarEventItem(
                    id = e.id,
                    uid = e.uid,
                    subscriptionId = e.subscriptionId,
                    summary = e.summary,
                    startDate = e.start?.date.orEmpty(),
                    startTime = e.start?.time,
                    endDate = e.end?.date,
                    endTime = e.end?.time,
                    allDay = e.allDay,
                    location = e.location
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun isNetworkUnavailableError(err: Throwable): Boolean {
        return err !is OpenTodoApiException ||
            err.statusCode in setOf(502, 503, 504) ||
            err.statusCode in 520..530
    }

    private fun isTransientOfflineError(err: Throwable): Boolean {
        return err !is OpenTodoApiException ||
            err.statusCode in 500..599 ||
            err.statusCode == 408 ||
            err.statusCode == 429
    }

    private suspend fun recordQueuedMutationFailure(
        id: String,
        retryCount: Int,
        err: Throwable,
        defaultMsg: String
    ) {
        val message = err.message ?: defaultMsg
        if (isTransientOfflineError(err)) {
            syncQueueRepository.deferDueToOffline(id, message)
        } else {
            syncQueueRepository.incrementRetry(id, retryCount, message)
        }
    }

    private suspend fun handleSyncFailure(err: Throwable) {
        val now = currentEpochMillis()
        val offline = isTransientOfflineError(err)
        val msg = err.message ?: "Offline"
        val targets = syncQueueRepository.getAllQueued().filter {
            it.status == "IN_FLIGHT" || (it.status == "PENDING" && it.next_attempt_at <= now)
        }
        targets.forEach {
            if (offline || it.status != "IN_FLIGHT") {
                // Never burn retry budget during outages or on PENDING ops that were never sent
                syncQueueRepository.deferDueToOffline(it.id, msg)
            } else {
                syncQueueRepository.incrementRetry(it.id, it.retry_count, msg)
            }
        }
        _syncStatus.value = _syncStatus.value.copy(
            connectionStatus = if (isNetworkUnavailableError(err)) ConnectionStatus.OFFLINE else ConnectionStatus.ERROR,
            lastError = msg
        )
        debugLogRepository.log("WARN", "Sync", "Sync deferred: $msg")
    }

    private fun ProjectDto.toDecryptedDomain() = ProjectItem(
        id = id,
        name = decrypt("project", id, "name", name),
        description = decrypt("project", id, "description", description),
        colorHex = color.ifBlank { "#2564CF" },
        iconName = icon?.takeIf { it.isNotBlank() } ?: "dot",
        position = position,
        archived = archived,
        status = status,
        parentId = parentId,
        workspaceId = workspaceId,
        createdAt = createdAt,
        updatedAt = createdAt,
        deletedAt = deletedAt
    )

    private fun LabelDto.toDecryptedDomain() = LabelItem(
        id = id,
        name = decrypt("label", id, "name", name),
        colorHex = color.ifBlank { "#64748B" },
        position = position,
        workspaceId = workspaceId,
        createdAt = createdAt,
        updatedAt = createdAt,
        deletedAt = deletedAt
    )

    private fun SectionDto.toDecryptedDomain() = SectionItem(
        id = id,
        projectId = projectId,
        name = decrypt("section", id, "name", name),
        iconName = icon,
        colorHex = color,
        aisle = aisle,
        flowMode = flowMode,
        position = position,
        createdAt = createdAt,
        updatedAt = createdAt,
        deletedAt = deletedAt
    )

    private fun SavedViewDto.toDecryptedDomain() = SavedViewItem(
        id = id,
        name = decrypt("view", id, "name", name),
        query = decrypt("view", id, "query", query),
        kind = kind,
        iconName = icon,
        colorHex = color.ifBlank { "#2564CF" },
        layout = layout,
        groupBy = groupBy,
        sortBy = sortBy,
        sortDir = sortDir,
        showCompleted = showCompleted,
        pinned = pinned,
        position = position,
        workspaceId = workspaceId,
        createdAt = createdAt,
        updatedAt = createdAt,
        deletedAt = deletedAt
    )

    private fun CustomFieldDto.toDecryptedDomain() = CustomFieldDefinitionItem(
        id = id,
        projectId = projectId,
        workspaceId = workspaceId,
        name = decrypt("field", id, "name", name),
        type = CustomFieldType.fromWire(type),
        optionsText = decrypt("field", id, "options", options),
        position = position,
        createdAt = createdAt,
        updatedAt = createdAt,
        deletedAt = deletedAt
    )

    private fun TaskDto.toDecryptedDomain() = TaskItem(
        id = id,
        projectId = projectId,
        sectionId = sectionId,
        title = decrypt("task", id, "title", title),
        description = decrypt("task", id, "description", description),
        priority = priority,
        isImportant = priority <= 2,
        dueDate = due?.date,
        dueTime = due?.time,
        dueTz = due?.tz,
        startDate = start,
        deadline = deadline,
        recurrence = recurrence,
        assigneeId = assigneeId,
        estimateMinutes = estimateMinutes,
        position = position,
        completedAt = completedAt,
        completedBy = completedBy,
        createdAt = createdAt,
        updatedAt = completedAt ?: createdAt,
        deletedAt = deletedAt
    )

    private fun JsonElement.asStr(): String? = (this as? JsonPrimitive)?.contentOrNull
    private fun JsonElement.asStrOrNull(fallback: String?): String? =
        if (this is JsonNull) null else (this as? JsonPrimitive)?.contentOrNull ?: fallback
    private fun JsonElement.asInt(): Int? = (this as? JsonPrimitive)?.intOrNull
    private fun JsonElement.asIntOrNull(): Int? =
        if (this is JsonNull) null else (this as? JsonPrimitive)?.intOrNull
    private fun JsonElement.asLong(): Long? = (this as? JsonPrimitive)?.longOrNull
    private fun JsonElement.asLongOrNull(fallback: Long?): Long? =
        if (this is JsonNull) null else (this as? JsonPrimitive)?.longOrNull ?: fallback
    private fun JsonElement.asDouble(): Double? = (this as? JsonPrimitive)?.doubleOrNull
    private fun JsonElement.asBool(): Boolean? = (this as? JsonPrimitive)?.booleanOrNull
}
