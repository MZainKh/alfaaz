package io.github.mzainkh.alfaaz

import android.app.Application
import android.content.ComponentName
import android.os.Looper
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import io.github.mzainkh.alfaaz.lyrics.LrclibTrack
import io.github.mzainkh.alfaaz.ui.LyricsSearch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.IOException

/** The search the user opens when Alfaaz finds no lyrics, or the wrong ones. Invented songs only. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w400dp-h800dp")
class LyricsSearchTest {
    private val synced = LrclibTrack(trackName = "Song", artistName = "Someone", albumName = "Album", duration = 225.0, syncedLyrics = "[00:01.00]la")
    private val plain = LrclibTrack(trackName = "Song (Live)", artistName = "Someone", plainLyrics = "la")
    private val empty = LrclibTrack(trackName = "Song (Remix)", artistName = "Someone")
    private val asked = mutableListOf<String>()
    private val picked = mutableListOf<LrclibTrack>()
    private var answer: (String) -> List<LrclibTrack> = { listOf(synced, plain, empty) }

    private val activity by lazy {
        val app = RuntimeEnvironment.getApplication()
        shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app, ComponentActivity::class.java))
        Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
    }

    private fun show(initial: String = "Someone Song") {
        activity.setContent {
            LyricsSearch(initial, search = { asked += it; answer(it) }, onPick = { picked += it })
        }
        idle()
    }

    @Test
    fun searchesForTheSongAtOnceAndListsResultsWithLyrics() {
        show()
        assertEquals(listOf("Someone Song"), asked)
        val shown = texts()
        assertTrue(shown.toString(), "Song" in shown && "Song (Live)" in shown)
        // Nothing to show for a result without lyrics.
        assertFalse(shown.toString(), "Song (Remix)" in shown)
        assertTrue(shown.toString(), "Someone · Album · 3:45" in shown)
        assertTrue(shown.toString(), "Synced lyrics" in shown && "Unsynced lyrics" in shown)
    }

    @Test
    fun pickingAResultHandsItBack() {
        show()
        click("Song (Live)")
        assertEquals(listOf(plain), picked)
    }

    @Test
    fun aFailedSearchCanBeTriedAgain() {
        answer = { throw IOException("offline") }
        show()
        assertTrue("Couldn't reach LRCLIB" in texts())
        answer = { listOf(synced) }
        click("Try again")
        assertEquals(2, asked.size)
        assertTrue("Song" in texts())
    }

    @Test
    fun saysSoWhenNothingMatches() {
        answer = { emptyList() }
        show()
        assertTrue("No matches. Try fewer words." in texts())
    }

    @Test
    fun aBlankSongAsksNothingUntilTheUserTypes() {
        show(initial = " ")
        assertEquals(emptyList<String>(), asked)
    }

    private fun root(): SemanticsNode =
        ((activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0) as ViewGroup).getChildAt(0) as RootForTest)
            .semanticsOwner.unmergedRootSemanticsNode

    private fun texts(): Set<String> {
        fun collect(node: SemanticsNode): List<String> =
            node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } + node.children.flatMap(::collect)
        return collect(root()).toSet()
    }

    private fun click(text: String) {
        fun find(node: SemanticsNode): SemanticsNode? =
            node.takeIf { it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text == text } == true }
                ?: node.children.firstNotNullOfOrNull(::find)
        val node = generateSequence(requireNotNull(find(root())) { "no \"$text\" on screen" }) { it.parent }
            .first { SemanticsActions.OnClick in it.config }
        node.config[SemanticsActions.OnClick].action!!.invoke()
        idle()
    }

    private fun idle() = repeat(5) { shadowOf(Looper.getMainLooper()).idle() }
}
