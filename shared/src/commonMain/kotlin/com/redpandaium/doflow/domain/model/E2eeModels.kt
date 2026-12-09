package com.redpandaium.doflow.domain.model

import kotlinx.serialization.Serializable

@Serializable
data class E2eeKeyRecord(
    val version: Int = 1,
    val kdf: Int = 1,
    val iterations: Int = 600_000,
    val salt: String,
    val wrappedByPassphrase: String,
    val wrappedByRecovery: String,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
)

data class E2eeState(
    val isEnabledOnServer: Boolean = false,
    val isUnlocked: Boolean = false,
    val encryptedItemDetected: Boolean = false,
    val keyRecord: E2eeKeyRecord? = null,
    val isUnlocking: Boolean = false,
    val errorMessage: String? = null
)
