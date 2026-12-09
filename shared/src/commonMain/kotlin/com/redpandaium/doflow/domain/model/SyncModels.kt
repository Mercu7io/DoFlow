package com.redpandaium.doflow.domain.model

enum class SyncStrategy {
    REALTIME,
    PERIODIC,
    MANUAL
}

enum class ConflictResolutionPolicy {
    LAST_WRITE_WINS,
    SERVER_WINS,
    CLIENT_WINS
}

enum class ConnectionStatus {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    SYNCING,
    OFFLINE,
    ERROR
}

data class SyncStatusState(
    val connectionStatus: ConnectionStatus = ConnectionStatus.DISCONNECTED,
    val pendingCount: Int = 0,
    val lastSyncedAt: Long? = null,
    val lastError: String? = null,
    val serverVersion: String? = null,
    val cursor: Long = 0L
)

data class ConnectionHealthResult(
    val healthy: Boolean,
    val serverVersion: String? = null,
    val authenticatedUserEmail: String? = null,
    val message: String = ""
)
