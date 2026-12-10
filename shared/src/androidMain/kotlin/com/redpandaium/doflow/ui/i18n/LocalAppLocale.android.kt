package com.redpandaium.doflow.ui.i18n

import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import androidx.activity.OnBackPressedDispatcherOwner
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidedValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.redpandaium.doflow.domain.model.AppLanguage
import java.util.Locale

actual object LocalAppLocale {
    @Composable
    actual fun provideValues(language: AppLanguage): Array<ProvidedValue<*>> {
        val baseContext = LocalContext.current
        val baseConfig = LocalConfiguration.current
        val activityResultOwner = LocalActivityResultRegistryOwner.current
            ?: baseContext.findOwner<ActivityResultRegistryOwner>()
        val backPressedOwner = LocalOnBackPressedDispatcherOwner.current
            ?: baseContext.findOwner<OnBackPressedDispatcherOwner>()

        val locale = remember(language.tag) { Locale.forLanguageTag(language.tag) }
        Locale.setDefault(locale)

        val localizedConfig = remember(baseConfig, locale) {
            Configuration(baseConfig).apply {
                setLocale(locale)
                setLayoutDirection(locale)
            }
        }
        val localizedContext = remember(baseContext, localizedConfig) {
            baseContext.createConfigurationContext(localizedConfig)
        }
        val layoutDirection = if (language.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr

        return buildList<ProvidedValue<*>> {
            add(LocalContext provides localizedContext)
            add(LocalConfiguration provides localizedConfig)
            add(LocalLayoutDirection provides layoutDirection)
            if (activityResultOwner != null) {
                add(LocalActivityResultRegistryOwner provides activityResultOwner)
            }
            if (backPressedOwner != null) {
                add(LocalOnBackPressedDispatcherOwner provides backPressedOwner)
            }
        }.toTypedArray()
    }

    private inline fun <reified T> Context.findOwner(): T? {
        var ctx: Context? = this
        while (ctx != null) {
            if (ctx is T) return ctx
            ctx = (ctx as? ContextWrapper)?.baseContext
        }
        return null
    }
}
