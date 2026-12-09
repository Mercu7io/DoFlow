package com.redpandaium.doflow.ui.i18n

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidedValue
import com.redpandaium.doflow.domain.model.AppLanguage

expect object LocalAppLocale {
    @Composable
    fun provideValues(language: AppLanguage): Array<ProvidedValue<*>>
}
