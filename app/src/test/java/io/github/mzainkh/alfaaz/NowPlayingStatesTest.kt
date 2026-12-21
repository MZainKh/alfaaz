package io.github.mzainkh.alfaaz

import android.animation.ValueAnimator
import android.app.Application
import android.content.ComponentName
import android.os.Looper
import android.os.SystemClock
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import io.github.mzainkh.alfaaz.lyrics.BREAK_MARK
import io.github.mzainkh.alfaaz.lyrics.LyricLine
import io.github.mzainkh.alfaaz.lyrics.Lyrics
import io.github.mzainkh.alfaaz.media.PlayerCommands
import io.github.mzainkh.alfaaz.media.TrackPlaybackState
import io.github.mzainkh.alfaaz.media.Transport
import io.github.mzainkh.alfaaz.state.LyricsController
import io.github.mzainkh.alfaaz.state.LyricsStatus
import io.github.mzainkh.alfaaz.state.LyricsUiState
import io.github.mzainkh.alfaaz.ui.ArtTheme
import io.github.mzainkh.alfaaz.ui.LyricsPane
import io.github.mzainkh.alfaaz.ui.NowPlayingUi
import io.github.mzainkh.alfaaz.ui.PlayerPanel
import io.github.mzainkh.alfaaz.ui.TapGate
import io.github.mzainkh.alfaaz.ui.TimingControls
import io.github.mzainkh.alfaaz.ui.TrackHeader
import io.github.mzainkh.alfaaz.ui.waveAmplitude
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowChoreographer
import java.time.Duration
import java.util.concurrent.TimeUnit

private const val FRAME_MS = 16L
private const val SETTLE_MS = 1_000L

/** The controls and the lyrics pane, in every state the lyrics can be in. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w400dp-h800dp")
class NowPlayingStatesTest {
    private val statuses = mapOf(
        "idle" to LyricsStatus.Idle,
        "loading" to LyricsStatus.Loading,
        "failed" to LyricsStatus.Failed,
        "synced" to LyricsStatus.Ready(Lyrics.Synced(List(8) { LyricLine(it * 2_000L, "Line $it") })),
        "plain" to LyricsStatus.Ready(Lyrics.Plain(List(8) { "Line $it" })),
        "instrumental" to LyricsStatus.Ready(Lyrics.Instrumental),
        "not found" to LyricsStatus.Ready(Lyrics.NotFound),
    )
    private var status by mutableStateOf<LyricsStatus>(LyricsStatus.Idle)
    private var playing by mutableStateOf(true)
    private lateinit var activity: ActivityController<ComponentActivity>

    private val commands = object : PlayerCommands {
        override fun play() {}
        override fun pause() {}
        override fun skipToNext() {}
        override fun skipToPrevious() {}
        override fun seekTo(positionMs: Long) {
            seeks += positionMs
        }
    }
    private val seeks = mutableListOf<Long>()
    private var canSeek by mutableStateOf(true)
    private var durationMs by mutableStateOf(200_000L)
    private var refreshes = 0
    private var searches = 0
    private var timings = 0
    private val nudges = mutableListOf<Long>()
    private var sheet by mutableStateOf(false)
    private val controller = object : LyricsController {
        override val state = MutableStateFlow(LyricsUiState())
        override fun refresh() {
            refreshes++
        }

        override fun nudgeOffset(deltaMs: Long) {
            nudges += deltaMs
        }
    }

    private fun playback() = TrackPlaybackState(
        packageName = "player",
        title = "Song",
        artist = "Artist",
        album = null,
        durationMs = durationMs,
        isPlaying = playing,
        positionMs = 30_000,
        updateElapsedMs = SystemClock.elapsedRealtime(),
        speed = 1f,
        transport = Transport(canPlay = true, canPause = true, canNext = true, canPrevious = true, canSeek = canSeek),
    )

    @Before
    fun show() {
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(FRAME_MS))
        val app = RuntimeEnvironment.getApplication()
        shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app, ComponentActivity::class.java))
        activity = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        activity.get().setContent {
            val state = LyricsUiState(trackKey = "song", title = "Song", artist = "Artist", status = status, activeIndex = 2)
            val ui = NowPlayingUi(state, { 2 }, playback(), null, controller, commands, TapGate(), onSearch = { searches++ }, onTiming = { timings++ })
            ArtTheme(Color(0xFF008080)) {
                Column(Modifier.fillMaxSize()) {
                    TrackHeader(ui)
                    LyricsPane(ui, Modifier.weight(1f).fillMaxWidth())
                    if (sheet) TimingControls(state, controller)
                    PlayerPanel(ui)
                }
            }
        }
        pass()
    }

    @After
    fun close() {
        animatorScale(1f)
        activity.pause().stop().destroy()
        pass()
    }

    @Test
    fun everyStateShowsTheControlsAndItsOwnContent() {
        for ((name, next) in statuses) {
            status = next
            pass()
            val shown = labels()
            assertTrue("$name: $shown", listOf("Previous", "Pause", "Next").all { it in shown })
            // Only synced lyrics have timing to adjust.
            assertEquals(name, name == "synced", "Timing +0.0 s" in shown.map(::plain))
            // The timing buttons wait in the sheet.
            assertFalse("$name: $shown", "Earlier" in shown || "Later" in shown)
            // Only lyrics on screen have a source to name.
            assertEquals(name, name == "synced", "Synced lyrics · LRCLIB" in shown)
            assertEquals(name, name == "plain", "Unsynced lyrics · LRCLIB" in shown)
            when (name) {
                "synced", "plain" -> assertTrue("$name: $shown", "Line 3" in shown)
                // The moving indicator, described for TalkBack, rather than words on screen.
                "loading" -> assertTrue("$name: $shown", "Loading lyrics…" in shown && "Loading lyrics…" !in texts())
                "failed" -> assertTrue("$name: $shown", "Couldn't reach LRCLIB" in shown)
                "instrumental" -> assertTrue("$name: $shown", "Instrumental" in shown)
                "not found" -> assertTrue("$name: $shown", "No lyrics found" in shown)
            }
        }
    }

    @Test
    fun aFailedLookupOffersToTryAgain() {
        status = LyricsStatus.Failed
        pass()
        click("Try again")
        assertEquals(1, refreshes)
        assertFalse("Search lyrics" in labels())
    }

    @Test
    fun noLyricsOffersASearch() {
        status = LyricsStatus.Ready(Lyrics.NotFound)
        pass()
        click("Search lyrics")
        assertEquals(1, searches)
        assertFalse("Try again" in labels())
    }

    @Test
    fun theTimingChipAsksForTheSheet() {
        status = statuses.getValue("synced")
        pass()
        click(labels().first { plain(it) == "Timing +0.0 s" })
        assertEquals(1, timings)
    }

    @Test
    fun theTimingSheetMovesTheLyricsEarlierAndLater() {
        status = statuses.getValue("synced")
        sheet = true
        pass()
        click("Earlier")
        click("Later")
        click("Later")
        assertEquals(listOf(-500L, 500L, 500L), nudges)
    }

    @Test
    fun thePlayButtonFollowsThePlayer() {
        playing = false
        pass()
        val shown = labels()
        assertTrue(shown.toString(), "Play" in shown)
        assertFalse(shown.toString(), "Pause" in shown)
    }

    /** The line being sung is told apart by size and blur alone, which a screen reader can't see. */
    @Test
    fun theCurrentLineSaysSoAndLinesSayWhatATapDoes() {
        status = statuses.getValue("synced")
        pass()
        assertEquals("Current line", row("Line 2").config.getOrNull(SemanticsProperties.StateDescription))
        assertNull(row("Line 3").config.getOrNull(SemanticsProperties.StateDescription))
        assertEquals("Play from this line", row("Line 3").config[SemanticsActions.OnClick].label)
    }

    @Test
    fun theCurrentLineSaysSoWhenThePlayerCannotSeek() {
        canSeek = false
        status = statuses.getValue("synced")
        pass()
        assertEquals("Current line", row("Line 2").config.getOrNull(SemanticsProperties.StateDescription))
        assertFalse(SemanticsActions.OnClick in row("Line 2").config)
    }

    @Test
    fun aPauseInTheSingingIsDescribed() {
        status = LyricsStatus.Ready(Lyrics.Synced(listOf(LyricLine(0, "Line 0"), LyricLine(4_000, BREAK_MARK), LyricLine(20_000, "Line 1"))))
        pass()
        assertTrue(labels().toString(), "Pause in the singing" in labels())
    }

    @Test
    fun theProgressBarCanBeReadAndMovedWithoutTouchingIt() {
        val bar = requireNotNull(bar()) { "no bar that a screen reader can move" }
        assertEquals(listOf("Song position"), bar.config.getOrNull(SemanticsProperties.ContentDescription))
        assertEquals(0.15f, bar.config[SemanticsProperties.ProgressBarRangeInfo].current, 0.02f)
        bar.config[SemanticsActions.SetProgress].action!!.invoke(0.5f)
        bar.config[SemanticsActions.SetProgress].action!!.invoke(1.5f)
        assertEquals(listOf(100_000L, 200_000L), seeks)
    }

    @Test
    fun theProgressBarIsOnlyReadWhenThePlayerCannotSeek() {
        canSeek = false
        pass()
        assertNull(bar())
        assertEquals(0.15f, position().current, 0.02f)
    }

    /** A live stream has no length, so any percentage would be wrong. */
    @Test
    fun aLiveStreamHasNoPositionToRead() {
        durationMs = 0
        pass()
        assertNull(bar())
        assertEquals(ProgressBarRangeInfo.Indeterminate, position())
    }

    @Test
    fun loadingIsPlainTextWithAnimationsOff() {
        animatorScale(0f)
        // The setting is read again when the screen comes back.
        activity.pause().resume()
        status = LyricsStatus.Loading
        pass()
        assertTrue("Loading lyrics…" in texts())
    }

    @Test
    fun theWaveStandsOnlyWhilePlayingWithAnimationsOn() {
        assertEquals(1f, waveAmplitude(playing = true, animationsOn = true))
        assertEquals(0f, waveAmplitude(playing = false, animationsOn = true))
        assertEquals(0f, waveAmplitude(playing = true, animationsOn = false))
        assertEquals(0f, waveAmplitude(playing = false, animationsOn = false))
    }

    /** Without the invisible marks that keep a number left to right. */
    private fun plain(text: String) = text.filter { Character.getType(it) != Character.FORMAT.toInt() }

    private fun root() =
        ((activity.get().findViewById<ViewGroup>(android.R.id.content).getChildAt(0) as ViewGroup).getChildAt(0) as RootForTest).semanticsOwner.unmergedRootSemanticsNode

    /** Taps the clickable node holding [text], as TalkBack would. */
    private fun click(text: String) {
        fun find(node: SemanticsNode): SemanticsNode? =
            node.takeIf { it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text == text } == true }
                ?: node.children.firstNotNullOfOrNull(::find)
        val node = generateSequence(requireNotNull(find(root())) { "no \"$text\" on screen" }) { it.parent }
            .first { SemanticsActions.OnClick in it.config }
        node.config[SemanticsActions.OnClick].action!!.invoke()
        pass()
    }

    /** The lyric row holding [text]: the node a screen reader stops at. */
    private fun row(text: String) = requireNotNull(find(root()) { node ->
        node.config.isMergingSemanticsOfDescendants && text in collect(node) { it.config.getOrNull(SemanticsProperties.Text).orEmpty().map { t -> t.text } }
    }) { "no row \"$text\"" }

    private fun bar() = find(root()) { SemanticsActions.SetProgress in it.config }

    /** What a screen reader reads from the progress bar. */
    private fun position() = requireNotNull(
        find(root()) { it.config.getOrNull(SemanticsProperties.ContentDescription) == listOf("Song position") },
    ) { "no progress bar" }.config[SemanticsProperties.ProgressBarRangeInfo]

    private fun find(node: SemanticsNode, matches: (SemanticsNode) -> Boolean): SemanticsNode? =
        node.takeIf(matches) ?: node.children.firstNotNullOfOrNull { find(it, matches) }

    /** Every text and description on screen. */
    private fun labels(): Set<String> = collect(root()) { node ->
        node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } +
            node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
    }

    /** Text drawn as text, not a description of an image. */
    private fun texts(): Set<String> = collect(root()) { node ->
        node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
    }

    private fun collect(node: SemanticsNode, read: (SemanticsNode) -> List<String>): Set<String> =
        (read(node) + node.children.flatMap { collect(it, read) }).toSet()

    /** The phone's animation speed; 0 is "Remove animations". Android keeps the setter hidden. */
    private fun animatorScale(scale: Float) {
        ValueAnimator::class.java.getMethod("setDurationScale", Float::class.javaPrimitiveType).invoke(null, scale)
    }

    private fun pass() {
        repeat((SETTLE_MS / FRAME_MS).toInt()) { shadowOf(Looper.getMainLooper()).idleFor(FRAME_MS, TimeUnit.MILLISECONDS) }
    }
}
