package com.redpandaium.doflow.di

import android.content.pm.ApplicationInfo
import com.redpandaium.doflow.data.local.DatabaseDriverFactory
import com.redpandaium.doflow.data.remote.RuntimeLoggingConfig
import com.redpandaium.doflow.data.security.PlatformSecureCredentialStore
import com.redpandaium.doflow.data.security.PlatformSecurityBlobStore
import com.redpandaium.doflow.data.security.SecureCredentialStore
import com.redpandaium.doflow.data.security.SecurityBlobStore
import com.redpandaium.doflow.platform.ExternalBrowserLauncher
import com.redpandaium.doflow.platform.SoundEffects
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

actual val platformModule = module {
    single { DatabaseDriverFactory(androidContext()) }
    single { RuntimeLoggingConfig(enableHttpLogging = (androidContext().applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0) }
    single<SecureCredentialStore> { PlatformSecureCredentialStore(androidContext()) }
    single<SecurityBlobStore> { PlatformSecurityBlobStore(androidContext()) }
    single { SoundEffects() }
    single { ExternalBrowserLauncher(androidContext()) }
}
