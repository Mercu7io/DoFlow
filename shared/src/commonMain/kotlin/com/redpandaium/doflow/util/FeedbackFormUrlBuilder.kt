package com.redpandaium.doflow.util

data class DeviceDiagnostics(
    val appVersionName: String,
    val appVersionCode: Long,
    val osSummary: String,
    val deviceModel: String,
    val languageCode: String
) {
    fun toPrefillValue(): String {
        val cleanVersion = appVersionName.trim().ifEmpty { "unknown" }
        val cleanOs = osSummary.trim().ifEmpty { "unknown" }
        val cleanModel = deviceModel.trim().ifEmpty { "unknown" }
        val cleanLang = languageCode.trim().ifEmpty { "en" }
        return "DoFlow v$cleanVersion ($appVersionCode) | $cleanOs | $cleanModel | $cleanLang"
    }
}

object FeedbackFormUrlBuilder {
    private const val ENTRY_PREFIX = "entry."

    /**
     * Replaces every `entry.*` query parameter value in [baseUrl] with the encoded [diagnostics]
     * summary while preserving all other query parameters (such as `usp=pp_url`) and fragments.
     */
    fun buildPrefilledFormUrl(
        baseUrl: String,
        diagnostics: DeviceDiagnostics,
        urlEncoder: (String) -> String
    ): String {
        val trimmed = baseUrl.trim()
        if (trimmed.isEmpty()) return ""
        val lower = trimmed.lowercase()
        if (!lower.startsWith("https://") && !lower.startsWith("http://")) return ""

        val fragmentIndex = trimmed.indexOf('#')
        val withoutFragment = if (fragmentIndex >= 0) trimmed.substring(0, fragmentIndex) else trimmed
        val fragment = if (fragmentIndex >= 0) trimmed.substring(fragmentIndex) else ""

        val queryIndex = withoutFragment.indexOf('?')
        if (queryIndex < 0) return trimmed

        val basePart = withoutFragment.substring(0, queryIndex)
        val rawQuery = withoutFragment.substring(queryIndex + 1)
        if (rawQuery.isEmpty()) return trimmed

        val encodedMetadata = urlEncoder(diagnostics.toPrefillValue())
        val updatedParams = rawQuery.split('&')
            .filter { it.isNotEmpty() }
            .map { pair ->
                val eqIndex = pair.indexOf('=')
                val rawKey = if (eqIndex >= 0) pair.substring(0, eqIndex) else pair
                if (rawKey.startsWith(ENTRY_PREFIX)) {
                    "$rawKey=$encodedMetadata"
                } else {
                    pair
                }
            }
        return if (updatedParams.isEmpty()) {
            basePart + fragment
        } else {
            "$basePart?${updatedParams.joinToString("&")}$fragment"
        }
    }
}
