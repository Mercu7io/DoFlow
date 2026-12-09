package com.redpandaium.doflow.ui.i18n

import android.content.res.Configuration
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

        return arrayOf(
            LocalContext provides localizedContext,
            LocalConfiguration provides localizedConfig,
            LocalLayoutDirection provides layoutDirection
        )
    }
}
