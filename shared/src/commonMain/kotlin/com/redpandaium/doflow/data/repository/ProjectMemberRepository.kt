package com.redpandaium.doflow.data.repository

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.redpandaium.doflow.data.remote.OpenTodoApiClient
import com.redpandaium.doflow.db.DoFlowDatabase
import com.redpandaium.doflow.db.ProjectMembers
import com.redpandaium.doflow.domain.model.ProjectMemberItem
import com.redpandaium.doflow.util.currentEpochMillis
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class ProjectMemberRepository(
    private val database: DoFlowDatabase,
    private val apiClient: OpenTodoApiClient,
    private val authRepository: AuthRepository
) {
    private val queries = database.projectMembersQueries

    fun observeMembersForProject(projectId: String): Flow<List<ProjectMemberItem>> =
        queries.selectMembersByProject(projectId)
            .asFlow()
            .mapToList(Dispatchers.IO)
            .map { rows -> rows.map { it.toDomain() } }

    suspend fun refreshMembers(projectId: String) {
        val session = authRepository.session.value ?: return
        val remote = runCatching {
            apiClient.fetchProjectMembers(session.serverUrl, session.bearerToken, projectId).members
        }.getOrNull() ?: return

        val now = currentEpochMillis()
        withContext(Dispatchers.IO) {
            database.transaction {
                queries.clearMembersForProject(projectId)
                remote.forEach { m ->
                    if (m.userId.isNotBlank()) {
                        queries.upsertProjectMember(
                            project_id = projectId,
                            user_id = m.userId,
                            name = m.name.ifBlank { m.email.ifBlank { m.userId } },
                            email = m.email,
                            role = m.role,
                            updated_at = now
                        )
                    }
                }
            }
        }
    }

    private fun ProjectMembers.toDomain(): ProjectMemberItem = ProjectMemberItem(
        projectId = project_id,
        userId = user_id,
        name = name,
        email = email,
        role = role,
        updatedAt = updated_at
    )
}
