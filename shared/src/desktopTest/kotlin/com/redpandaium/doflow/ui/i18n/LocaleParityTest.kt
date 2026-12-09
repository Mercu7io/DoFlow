package com.redpandaium.doflow.ui.i18n

import com.redpandaium.doflow.domain.model.AppLanguage
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LocaleParityTest {

    @Test
    fun allTenLocalesHaveExactKeyParityAndNonEmptyStrings() {
        val candidates = listOf(
            File("src/commonMain/composeResources"),
            File("shared/src/commonMain/composeResources")
        )
        val resRoot = candidates.firstOrNull { it.exists() }
            ?: error("Could not locate composeResources directory from ${File(".").absolutePath}")

        val expectedFolders = mapOf(
            AppLanguage.ENGLISH to "values",
            AppLanguage.SPANISH to "values-es",
            AppLanguage.CHINESE_SIMPLIFIED to "values-zh",
            AppLanguage.FRENCH to "values-fr",
            AppLanguage.GERMAN to "values-de",
            AppLanguage.PORTUGUESE to "values-pt",
            AppLanguage.JAPANESE to "values-ja",
            AppLanguage.ARABIC to "values-ar",
            AppLanguage.HINDI to "values-hi",
            AppLanguage.ITALIAN to "values-it"
        )
        assertEquals(10, expectedFolders.size)

        val parsed = expectedFolders.mapValues { (_, folder) ->
            val xmlFile = File(resRoot, "$folder/strings.xml")
            assertTrue(xmlFile.exists(), "Missing locale file: ${xmlFile.absolutePath}")
            parseStringsXml(xmlFile)
        }

        val baselineKeys = parsed.getValue(AppLanguage.ENGLISH).keys
        assertTrue(baselineKeys.isNotEmpty())

        parsed.forEach { (lang, entries) ->
            assertEquals(baselineKeys, entries.keys, "Key mismatch in locale $lang")
            entries.forEach { (key, value) ->
                assertTrue(value.isNotBlank(), "Blank translation for key '$key' in locale $lang")
            }
        }
    }

    @Test
    fun rtlFlagIsEnabledOnlyForArabic() {
        assertTrue(AppLanguage.ARABIC.isRtl)
        AppLanguage.entries.filter { it != AppLanguage.ARABIC }.forEach { lang ->
            assertFalse(lang.isRtl, "$lang should be LTR")
        }
    }

    private fun parseStringsXml(file: File): Map<String, String> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val nodes = doc.getElementsByTagName("string")
        val map = linkedMapOf<String, String>()
        for (i in 0 until nodes.length) {
            val el = nodes.item(i)
            val name = el.attributes.getNamedItem("name")?.nodeValue ?: continue
            map[name] = el.textContent.orEmpty()
        }
        return map
    }
}
