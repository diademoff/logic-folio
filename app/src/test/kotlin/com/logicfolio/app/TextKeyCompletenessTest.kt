package com.logicfolio.app

import com.logicfolio.app.ui.TextKeyResolver
import com.logicfolio.showcase.ShowcaseRegistry
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TextKeyCompletenessTest {

    @Test
    fun everyShowcaseTextKeyResolvesToStringResource() {
        val keys = ShowcaseRegistry.allTextKeys()
        assertTrue("ShowcaseRegistry must expose TextKeys", keys.isNotEmpty())
        for (key in keys) {
            assertTrue("Missing TextKeyResolver mapping for ${key.value}", TextKeyResolver.hasKey(key))
            assertTrue("Invalid resource id for ${key.value}", TextKeyResolver.resolve(key) != 0)
        }
    }

    @Test
    fun allEightLocalesHaveIdenticalNonEmptyStringKeysAndPlaceholders() {
        val resDir = locateResDir()
        val locales = listOf(
            "values",
            "values-ru",
            "values-de",
            "values-es",
            "values-fr",
            "values-ar",
            "values-b+zh+Hans",
            "values-pt-rBR",
        )
        val base = parseStringKeys(File(resDir, "values"))
        assertTrue("Missing base resources", base.size > 400)
        val placeholderRegex = Regex("%\\d+\\$[sd]")

        for (key in ShowcaseRegistry.allTextKeys()) {
            assertTrue("Base resources missing showcase key '${key.value}'", key.value in base)
        }

        for (locale in locales) {
            val map = parseStringKeys(File(resDir, locale))
            val missing = base.keys - map.keys
            val extra = map.keys - base.keys
            assertEquals("Missing keys in $locale", emptySet<String>(), missing)
            assertEquals("Extra keys in $locale", emptySet<String>(), extra)
            for ((k, v) in map) {
                assertTrue("Blank value for '$k' in $locale", v.isNotBlank())
                val expectedPh = placeholderRegex.findAll(base.getValue(k)).map { it.value }.sorted().toList()
                val actualPh = placeholderRegex.findAll(v).map { it.value }.sorted().toList()
                assertEquals("Placeholder mismatch for '$k' in $locale", expectedPh, actualPh)
            }
        }
    }

    private fun locateResDir(): File {
        val candidates = listOf(
            File("src/main/res"),
            File("app/src/main/res"),
        )
        return candidates.firstOrNull { it.isDirectory }
            ?: error("Could not locate app/src/main/res from ${File(".").absolutePath}")
    }

    private fun parseStringKeys(directory: File): Map<String, String> {
        val files = checkNotNull(directory.listFiles()) { "Missing locale ${directory.name}" }
        val parser = DocumentBuilderFactory.newInstance().newDocumentBuilder()
        val out = LinkedHashMap<String, String>()
        for (file in files.filter { it.extension == "xml" }.sortedBy { it.name }) {
            val nodes = parser.parse(file).getElementsByTagName("string")
            for (i in 0 until nodes.length) {
                val el = nodes.item(i)
                val name = el.attributes.getNamedItem("name").nodeValue
                assertTrue("Duplicate string '$name' in ${directory.name}", name !in out)
                out[name] = el.textContent ?: ""
            }
        }
        return out
    }
}
