package io.github.mzainkh.alfaaz

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/** The lyrics database records which songs were played, so no backup or transfer may carry any of its files. */
class BackupRulesTest {
    private fun parse(path: String): Element =
        DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
            .newDocumentBuilder().parse(File(path)).documentElement

    private fun Element.elements() = (0 until childNodes.length).map { childNodes.item(it) }.filterIsInstance<Element>()

    @Test
    fun legacyBackupStaysOffAndTheRulesFileIsUsed() {
        val app = parse("src/main/AndroidManifest.xml").elements().single { it.tagName == "application" }
        assertEquals("false", app.getAttributeNS(ANDROID, "allowBackup"))
        assertEquals("@xml/data_extraction_rules", app.getAttributeNS(ANDROID, "dataExtractionRules"))
    }

    @Test
    fun bothSectionsExcludeTheWholeDatabaseDomain() {
        val rules = parse("src/main/res/xml/data_extraction_rules.xml")
        assertEquals(listOf("cloud-backup", "device-transfer"), rules.elements().map { it.tagName })
        for (section in rules.elements()) {
            val entries = section.elements()
            assertFalse("${section.tagName} must not include anything", entries.any { it.tagName == "include" })
            // No path: the rule covers lyrics.db and its -journal, -shm and -wal files, and anything added later.
            val database = entries.filter { it.tagName == "exclude" && it.getAttribute("domain") == "database" }
            assertEquals("${section.tagName} database rules", listOf(""), database.map { it.getAttribute("path") })
        }
    }

    private companion object {
        const val ANDROID = "http://schemas.android.com/apk/res/android"
    }
}
