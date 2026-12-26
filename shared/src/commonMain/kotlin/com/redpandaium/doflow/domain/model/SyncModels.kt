package com.redpandaium.doflow.domain.model

enum class SyncStrategy {
    REALTIME,
    PERIODIC,
    MANUAL
}

enum class BackgroundSyncLevel {
    OFF,
    BATTERY_SAVER,
    BALANCED,
    RESPONSIVE;

    fun toLegacySyncStrategy(): SyncStrategy = when (this) {
        OFF -> SyncStrategy.MANUAL
        BATTERY_SAVER -> SyncStrategy.PERIODIC
        BALANCED, RESPONSIVE -> SyncStrategy.REALTIME
    }

    companion object {
        fun fromLegacy(strategy: SyncStrategy): BackgroundSyncLevel = when (strategy) {
            SyncStrategy.MANUAL -> OFF
            SyncStrategy.PERIODIC -> BATTERY_SAVER
            SyncStrategy.REALTIME -> BALANCED
        }
    }
}

enum class DesktopCloseBehavior {
    ASK,
    MINIMIZE_TO_TRAY,
    EXIT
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
