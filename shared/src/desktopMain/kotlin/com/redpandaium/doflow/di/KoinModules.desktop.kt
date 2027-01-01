package com.redpandaium.doflow.di

import com.redpandaium.doflow.data.local.DatabaseDriverFactory
import com.redpandaium.doflow.data.remote.RuntimeLoggingConfig
import com.redpandaium.doflow.data.security.PlatformSecureCredentialStore
import com.redpandaium.doflow.data.security.PlatformSecurityBlobStore
import com.redpandaium.doflow.data.security.SecureCredentialStore
import com.redpandaium.doflow.data.security.SecurityBlobStore
import com.redpandaium.doflow.platform.ExternalBrowserLauncher
import com.redpandaium.doflow.platform.SoundEffects
import org.koin.dsl.module

actual val platformModule = module {
    single { DatabaseDriverFactory() }
    single {
        RuntimeLoggingConfig(
            enableHttpLogging = System.getProperty("jpackage.app-version").isNullOrBlank() ||
                java.lang.Boolean.getBoolean("doflow.debug.http")
        )
    }
    single<SecureCredentialStore> { PlatformSecureCredentialStore() }
    single<SecurityBlobStore> { PlatformSecurityBlobStore() }
    single { SoundEffects() }
    single { ExternalBrowserLauncher() }
}
