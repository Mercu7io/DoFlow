package com.redpandaium.doflow.di

import com.redpandaium.doflow.data.local.DatabaseDriverFactory
import com.redpandaium.doflow.data.security.PlatformSecureCredentialStore
import com.redpandaium.doflow.data.security.SecureCredentialStore
import com.redpandaium.doflow.platform.ExternalBrowserLauncher
import com.redpandaium.doflow.platform.SoundEffects
import org.koin.dsl.module

actual val platformModule = module {
    single { DatabaseDriverFactory() }
    single<SecureCredentialStore> { PlatformSecureCredentialStore() }
    single { SoundEffects() }
    single { ExternalBrowserLauncher() }
}
