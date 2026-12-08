package io.github.mzainkh.alfaaz

import org.junit.Assert.assertEquals
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/** API 26-27 still allow cleartext by default, so the app has to refuse it itself. */
class NetworkSecurityConfigTest {
    private fun parse(path: String): Element =
        DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
            .newDocumentBuilder().parse(File(path)).documentElement

    private fun Element.elements() = (0 until childNodes.length).map { childNodes.item(it) }.filterIsInstance<Element>()

    private fun Element.children(name: String) = elements().filter { it.tagName == name }

    @Test
    fun theAppPointsAtTheConfigAndRefusesCleartext() {
        val app = parse("src/main/AndroidManifest.xml").children("application").single()
        assertEquals("false", app.getAttributeNS(ANDROID, "usesCleartextTraffic"))
        assertEquals("@xml/network_security_config", app.getAttributeNS(ANDROID, "networkSecurityConfig"))
    }

    @Test
    fun theConfigRefusesCleartextAndTrustsOnlyTheSystem() {
        val config = parse("src/main/res/xml/network_security_config.xml")
        assertEquals("network-security-config", config.tagName)
        val base = config.children("base-config").single()
        assertEquals("false", base.getAttribute("cleartextTrafficPermitted"))
        val certificates = base.children("trust-anchors").single().children("certificates")
        assertEquals(listOf("system"), certificates.map { it.getAttribute("src") })
        // Nothing may widen the base: no per-domain exceptions, no debug trust, no pins (lrclib.net rotates certs).
        assertEquals(listOf("base-config"), config.elements().map { it.tagName })
        assertEquals(0, config.getElementsByTagName("pin-set").length)
    }

    private companion object {
        const val ANDROID = "http://schemas.android.com/apk/res/android"
    }
}
