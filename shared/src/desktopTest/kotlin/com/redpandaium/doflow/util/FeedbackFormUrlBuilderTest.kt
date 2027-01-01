package com.redpandaium.doflow.util

import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FeedbackFormUrlBuilderTest {

    private val encoder: (String) -> String = { raw ->
        URLEncoder.encode(raw, StandardCharsets.UTF_8.name()).replace("+", "%20")
    }

    private val sampleDiagnostics = DeviceDiagnostics(
        appVersionName = "1.0.10",
        appVersionCode = 22L,
        osSummary = "Android 15 (API 35)",
        deviceModel = "Samsung SM-S928B",
        languageCode = "fr"
    )

    @Test
    fun replacesEntryParameterWithEncodedMetadataAndPreservesOtherParams() {
        val baseUrl =
            "https://docs.google.com/forms/d/e/1FAIpQLSdqpInkmeMXnFKRMyW0HvjIcnkYhH-q0AZn4xilXBaipajBcw/viewform?usp=pp_url&entry.113185345=App.Details"
        val result = FeedbackFormUrlBuilder.buildPrefilledFormUrl(baseUrl, sampleDiagnostics, encoder)

        assertTrue(result.contains("usp=pp_url"))
        assertTrue(!result.contains("App.Details"))
        val expectedEncoded = encoder("DoFlow v1.0.10 (22) | Android 15 (API 35) | Samsung SM-S928B | fr")
        assertTrue(result.contains("entry.113185345=$expectedEncoded"))
        assertTrue(result.startsWith("https://docs.google.com/forms/d/e/"))
    }

    @Test
    fun handlesEdgeCases_multipleEntries_fragment_specialChars_noQuery_andInvalidScheme() {
        val specialDiag = DeviceDiagnostics(
            appVersionName = "2.0+beta",
            appVersionCode = 99L,
            osSummary = "Windows 11 & Test",
            deviceModel = "PC=Café",
            languageCode = "ja"
        )
        val multi = "https://example.com/form?usp=pp_url&entry.1=old1&entry.2=old2#top"
        val multiResult = FeedbackFormUrlBuilder.buildPrefilledFormUrl(multi, specialDiag, encoder)
        val encoded = encoder(specialDiag.toPrefillValue())
        assertEquals(
            "https://example.com/form?usp=pp_url&entry.1=$encoded&entry.2=$encoded#top",
            multiResult
        )

        val noQuery = "https://example.com/form"
        assertEquals(noQuery, FeedbackFormUrlBuilder.buildPrefilledFormUrl(noQuery, sampleDiagnostics, encoder))
        assertEquals("", FeedbackFormUrlBuilder.buildPrefilledFormUrl("javascript:alert(1)", sampleDiagnostics, encoder))
        assertEquals("", FeedbackFormUrlBuilder.buildPrefilledFormUrl("   ", sampleDiagnostics, encoder))
    }
}
