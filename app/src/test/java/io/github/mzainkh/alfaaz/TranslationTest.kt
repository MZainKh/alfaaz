package io.github.mzainkh.alfaaz

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import android.view.View
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.Locale

/** Every interface string is translated into Urdu and Arabic, with the same placeholders, right to left. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class TranslationTest {
    private val languages = listOf("ur", "ar")

    /** The same in every language: punctuation and commands. */
    private val shared = setOf("separator", "help_dhu_command")

    private val placeholder = Regex("""%(\d+\$)?[-+ 0#,(]*\d*(\.\d+)?[a-zA-Z]""")

    private fun context(tag: String): Context {
        val app = RuntimeEnvironment.getApplication()
        val config = Configuration(app.resources.configuration).apply { setLocale(Locale.forLanguageTag(tag)) }
        return app.createConfigurationContext(config)
    }

    private val strings = R.string::class.java.fields.associate { it.name to it.getInt(null) }

    @Test
    fun everyStringIsTranslated() {
        val english = context("en")
        assertTrue("found the app's strings", strings.size > 40)
        for (tag in languages) {
            val local = context(tag)
            for ((name, id) in strings) {
                val text = local.getString(id)
                assertTrue("$tag/$name is empty", text.isNotBlank())
                if (name !in shared) assertNotEquals("$tag/$name is still English", english.getString(id), text)
            }
        }
    }

    @Test
    fun translationsKeepThePlaceholders() {
        val english = context("en")
        for (tag in languages) {
            val local = context(tag)
            for ((name, id) in strings) {
                val expected = placeholder.findAll(english.getString(id)).map { it.value }.sorted().toList()
                val actual = placeholder.findAll(local.getString(id)).map { it.value }.sorted().toList()
                assertEquals("$tag/$name placeholders", expected, actual)
            }
        }
    }

    @Test
    fun urduAndArabicLayOutRightToLeft() {
        for (tag in languages) {
            assertEquals(tag, View.LAYOUT_DIRECTION_RTL, context(tag).resources.configuration.layoutDirection)
        }
        assertEquals(View.LAYOUT_DIRECTION_LTR, context("en").resources.configuration.layoutDirection)
    }
}
