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
import com.redpandaium.doflow.data.repository.AuthRepository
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
import com.redpandaium.doflow.util.currentEpochMillis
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
import kotlinx.coroutines.launch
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
    private val customFieldRepository: CustomFieldRepository? = null
) {
    private val _syncStatus = MutableStateFlow(SyncStatusState())
    val syncStatus: StateFlow<SyncStatusState> = _syncStatus.asStateFlow()

    private val syncMutex = Mutex()
    private var loopJob: Job? = null

    fun startBackgroundLoop(scope: CoroutineScope) {
        if (loopJob?.isActive == true) return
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

            // Observe pending count continuously for UI status badge
            launch {
                syncQueueRepository.observePendingCount().collect { count ->
                    _syncStatus.value = _syncStatus.value.copy(pendingCount = count)
                }
            }

            // Real-time debounced push without cancelling in-flight syncs (coalesces rapid edits)
            launch {
                @OptIn(FlowPreview::class)
                combine(
                    settingsRepository.observeSettings(),
                    syncQueueRepository.observePendingActivitySignal(),
                    authRepository.session
                ) { settings, activity, session ->
                    val (pending, latestTs) = activity
                    Triple(settings.syncStrategy, if (pending > 0 && session != null) latestTs else -1L, pending)
                }
                    .distinctUntilChanged()
                    .debounce(1500L)
                    .collect { (strategy, _, pending) ->
                        if (strategy == SyncStrategy.REALTIME && pending > 0 && authRepository.session.value != null) {
                            syncNow(forceFullResync = false)
                        }
                    }
            }

            // Real-time Server-Sent Events (/api/v1/sync/events) wake-up stream
            launch {
                combine(settingsRepository.observeSettings(), authRepository.session) { settings, session ->
                    if (settings.syncStrategy == SyncStrategy.REALTIME) session else null
                }
                    .distinctUntilChanged()
                    .collectLatest { activeSession ->
                        if (activeSession == null) return@collectLatest
                        var backoffMs = 2_000L
                        while (true) {
                            try {
                                val deviceId = activeSession.deviceId.ifBlank { settingsRepository.getOrCreateDeviceId() }
                                apiClient.streamSyncEvents(
                                    serverUrl = activeSession.serverUrl,
                                    bearerToken = activeSession.bearerToken,
                                    deviceId = deviceId
                                ) { remoteCursor ->
                                    backoffMs = 2_000L
                                    if (remoteCursor > settingsRepository.getSyncCursor()) {
                                        syncNow(forceFullResync = false)
                                    }
                                }
                                backoffMs = 2_000L
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: OpenTodoApiException) {
                                if (e.statusCode == 401) {
                                    authRepository.refreshTokenIfPossible()
                                }
                            } catch (_: Exception) {
                                // Stream interrupted; fall back cleanly to backoff + periodic safety loop
                            }
                            delay(backoffMs)
                            backoffMs = minOf(backoffMs * 2L, 30_000L)
                        }
                    }
            }

            // Periodic background delta sync loop
            while (true) {
                val settings = settingsRepository.getSettings()
                val intervalMs = when (settings.syncStrategy) {
                    SyncStrategy.REALTIME -> 45_000L
                    SyncStrategy.PERIODIC -> settings.periodicSyncIntervalMinutes * 60_000L
                    SyncStrategy.MANUAL -> 60_000L
                }
                if (authRepository.session.value != null && settings.syncStrategy != SyncStrategy.MANUAL) {
                    syncNow(forceFullResync = false)
                }
                delay(intervalMs)
            }
        }
    }

    suspend fun syncNow(forceFullResync: Boolean = false): Boolean = syncMutex.withLock {
        var session = authRepository.session.value ?: run {
            _syncStatus.value = _syncStatus.value.copy(
                connectionStatus = ConnectionStatus.DISCONNECTED,
                lastError = null
            )
            return@withLock false
        }

        _syncStatus.value = _syncStatus.value.copy(
            connectionStatus = ConnectionStatus.SYNCING,
            lastError = null
        )

        return try {
            executeSyncWithSession(session, forceFullResync)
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
                        executeSyncWithSession(session, forceFullResync)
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
        forceFullResync: Boolean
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
        if (wasZeroCursor || needsRepairV3) {
            bootstrapSnapshot(session, policy)
            if (needsRepairV3) settingsRepository.markSyncRepairV3Done()
        }

        // 1. Push pending time entries (Pomodoro sessions)
        val pendingAll = syncQueueRepository.getPendingMutations()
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
                syncQueueRepository.incrementRetry(entry.id, entry.retry_count, err.message ?: "Time entry sync failed")
            }
        }

        // 2. Push CRDT ops & pull remote delta ops via /api/v1/sync
        val crdtPending = pendingAll.filter { it.operation_kind == "CRDT_OP" }
        val opsToSend = crdtPending.map { row ->
            val rawElement = runCatching {
                HttpClientFactory.json.parseToJsonElement(row.payload_json)
            }.getOrDefault(JsonPrimitive(row.payload_json))
            val valueElement = sealOutboundValueIfNeeded(
                entity = row.entity_type,
                entityId = row.entity_id,
                field = row.field_name,
                rawElement = rawElement
            )
            SyncOpDto(
                id = row.op_id,
                entity = row.entity_type,
                entityId = row.entity_id,
                field = row.field_name,
                value = valueElement,
                ts = row.client_timestamp,
                device = deviceId
            )
        }
        crdtPending.forEach { syncQueueRepository.markInFlight(it.id) }

        var cursor = settingsRepository.getSyncCursor()
        var pendingOpsForFirstBatch = opsToSend
        var hasMore = true
        var lastGeneration = settingsRepository.getSyncGeneration()

        while (hasMore) {
            val response = apiClient.sync(
                serverUrl = session.serverUrl,
                bearerToken = session.bearerToken,
                request = SyncRequestDto(
                    cursor = cursor,
                    device = deviceId,
                    ops = pendingOpsForFirstBatch
                )
            )
            if (pendingOpsForFirstBatch.isNotEmpty()) {
                if (response.rejected.isNotEmpty()) {
                    debugLogRepository.log("WARN", "Sync", "Server rejected ${response.rejected.size} op(s): ${response.rejected.take(3)}")
                }
                crdtPending.forEach {
                    syncQueueRepository.markSucceeded(it.id)
                    if (it.entity_type == "task") {
                        taskRepository.markTaskSynced(it.entity_id)
                    }
                }
                pendingOpsForFirstBatch = emptyList()
            }

            applyIncomingSyncOps(response.ops, policy)
            cursor = response.cursor
            lastGeneration = response.generation ?: lastGeneration
            hasMore = response.hasMore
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
        debugLogRepository.log("INFO", "Sync", "Delta sync complete (cursor=$cursor, pushed=${crdtPending.size})")
        return true
    }

    private suspend fun bootstrapSnapshot(session: AuthSession, policy: ConflictResolutionPolicy) {
        val projects = apiClient.fetchProjects(session.serverUrl, session.bearerToken).projects
        val labels = apiClient.fetchLabels(session.serverUrl, session.bearerToken).labels
        val tasks = apiClient.fetchTasks(session.serverUrl, session.bearerToken).tasks
        val sections = if (sectionRepository != null) {
            runCatching { apiClient.fetchSections(session.serverUrl, session.bearerToken).sections }.getOrDefault(emptyList())
        } else emptyList()
        val views = if (savedViewRepository != null) {
            runCatching { apiClient.fetchViews(session.serverUrl, session.bearerToken).views }.getOrDefault(emptyList())
        } else emptyList()
        val fields = if (customFieldRepository != null) {
            runCatching { apiClient.fetchFields(session.serverUrl, session.bearerToken).fields }.getOrDefault(emptyList())
        } else emptyList()

        val byId = tasks.associateBy { it.id }
        val rootTasks = tasks.filter { it.parentId == null }
        val subtasks = tasks.filter { it.parentId != null }

        taskRepository.runInWriteTransaction {
            for (p in projects) {
                projectRepository.applyRemoteProjectInTx(p.toDecryptedDomain(), policy, authoritativeSnapshot = true)
            }
            for (l in labels) {
                labelRepository.applyRemoteLabelInTx(l.toDecryptedDomain())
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
                subtaskRepository.removeSubtaskRowInTx(t.id)
                taskRepository.applyRemoteTaskInTx(t.toDecryptedDomain(), policy, authoritativeSnapshot = true)
                labelRepository.replaceTaskLabelsFromRemoteInTx(t.id, t.labels)
            }
            for (s in subtasks) {
                // Resolve multi-level subtask trees up to the root task so nested subtasks never get orphaned
                var rootParentId = s.parentId!!
                val visited = hashSetOf(s.id)
                while (byId[rootParentId]?.parentId != null && visited.add(rootParentId)) {
                    rootParentId = byId[rootParentId]!!.parentId!!
                }
                taskRepository.removeTaskRowInTx(s.id)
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
        }
    }

    private suspend fun applyIncomingSyncOps(ops: List<SyncOpDto>, policy: ConflictResolutionPolicy) {
        if (ops.isEmpty()) return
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
                        val existing = projectRepository.getProjectByIdInTx(entityId)
                        val updated = ProjectItem(
                            id = entityId,
                            name = fields["name"]?.asStr()?.let { dec("name", it) } ?: existing?.name ?: "Untitled List",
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
                            if (existingTask != null) {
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
                            if (existingSubtask != null) {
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

                            val task = TaskItem(
                                id = entityId,
                                projectId = if ("project_id" in fields) fields["project_id"]?.asStrOrNull(null) else existingTask?.projectId,
                                sectionId = if ("section_id" in fields) fields["section_id"]?.asStrOrNull(null) else existingTask?.sectionId,
                                title = fields["title"]?.asStr()?.let { dec("title", it) } ?: existingTask?.title ?: existingSubtask?.title ?: "Task",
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
                                deletedAt = if ("deleted_at" in fields) fields["deleted_at"]?.asLongOrNull(null) else existingTask?.deletedAt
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
        rawElement: JsonElement
    ): JsonElement {
        val repo = e2eeRepository ?: return rawElement
        val prim = rawElement as? JsonPrimitive ?: return rawElement
        if (!prim.isString) return rawElement
        val rawStr = prim.contentOrNull ?: return rawElement
        if (OpenTodoE2eeCrypto.isCiphertext(rawStr)) return rawElement
        val isShared = if (entity == "project") {
            projectRepository.getProjectByIdInTx(entityId)?.workspaceId != null
        } else {
            false
        }
        val sealed = repo.sealOutboundFieldIfNeeded(entity, entityId, field, rawStr, isShared)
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

    private suspend fun handleSyncFailure(err: Throwable) {
        val now = currentEpochMillis()
        val targets = syncQueueRepository.getAllQueued().filter {
            it.status == "IN_FLIGHT" || (it.status == "PENDING" && it.next_attempt_at <= now)
        }
        targets.forEach {
            syncQueueRepository.incrementRetry(it.id, it.retry_count, err.message ?: "Sync failed")
        }
        val msg = err.message ?: "Offline"
        _syncStatus.value = _syncStatus.value.copy(
            connectionStatus = if (err is OpenTodoApiException) ConnectionStatus.ERROR else ConnectionStatus.OFFLINE,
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
