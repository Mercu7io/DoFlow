package com.redpandaium.doflow.ui.i18n

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidedValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.redpandaium.doflow.domain.model.AppLanguage
import java.util.Locale

private val LocalLanguageTag = staticCompositionLocalOf { "en" }

actual object LocalAppLocale {
    @Composable
    actual fun provideValues(language: AppLanguage): Array<ProvidedValue<*>> {
        Locale.setDefault(Locale.forLanguageTag(language.tag))
        val layoutDirection = if (language.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
        return arrayOf(
            LocalLanguageTag provides language.tag,
            LocalLayoutDirection provides layoutDirection
        )
    }
}
