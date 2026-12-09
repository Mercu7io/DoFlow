package com.redpandaium.doflow.platform

expect class SoundEffects {
    fun playCompletionChime()
}

expect class ExternalBrowserLauncher {
    fun openUrl(url: String)
}
