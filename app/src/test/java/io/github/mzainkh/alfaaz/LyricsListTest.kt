package io.github.mzainkh.alfaaz

import android.app.Application
import android.content.ComponentName
import android.os.Looper
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import io.github.mzainkh.alfaaz.lyrics.LyricLine
import io.github.mzainkh.alfaaz.ui.SyncedLyricsList
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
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

/** Long enough for any scroll to come to rest. */
private const val SETTLE_MS = 2_000L

/** Short enough that the lyrics are still on the move. */
private const val MID_SCROLL_MS = 96L

/** Where the active line comes to rest, as a share of the list's height. */
private const val ANCHOR = 0.3f

/** A little longer than the lyrics wait after a drag before they follow again. */
private const val RESUME_MS = 3_200L

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w400dp-h800dp")
class LyricsListTest {
    private val lines = List(60) { LyricLine(it * 2_000L, "Line $it") }
    private var active by mutableIntStateOf(10)
    private val seeks = mutableListOf<Int>()
    private lateinit var activity: ActivityController<ComponentActivity>
    private lateinit var view: View

    @Before
    fun show() {
        // Frames arrive with the clock; otherwise a whole animation runs in one idle.
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(FRAME_MS))
        val app = RuntimeEnvironment.getApplication()
        shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app, ComponentActivity::class.java))
        activity = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        activity.get().setContent {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                SyncedLyricsList(lines, { active }, { seeks += it }, null, 0, maxHeight, Modifier.fillMaxSize())
            }
        }
        pass(SETTLE_MS)
        view = activity.get().findViewById<ViewGroup>(android.R.id.content).getChildAt(0)
    }

    @After
    fun close() {
        activity.pause().stop().destroy()
        // Compose's main dispatcher outlives a test, so leave it nothing half done.
        pass(SETTLE_MS)
    }

    @Test
    fun theActiveLineRestsAtTheAnchor() {
        assertEquals(listOf(10), tapAnchor())

        active = 11
        pass(SETTLE_MS)
        assertEquals(listOf(11), tapAnchor())
    }

    @Test
    fun aTapWhileTheNextLineScrollsInSeeksAndKeepsFollowing() {
        active = 11
        pass(MID_SCROLL_MS)
        assertEquals(1, tapAnchor().size)

        active = 14
        pass(SETTLE_MS)
        assertEquals(listOf(14), tapAnchor())
    }

    @Test
    fun theLyricsHoldStillUnderASlowTap() {
        active = 11
        pass(MID_SCROLL_MS)
        assertEquals(1, tapAnchor(holdMs = 350).size)
    }

    @Test
    fun aTapDuringALongJumpSeeksAndKeepsFollowing() {
        active = 40
        pass(MID_SCROLL_MS)
        assertEquals(1, tapAnchor().size)

        pass(SETTLE_MS)
        assertEquals(listOf(40), tapAnchor())

        // And back again, to a line far above.
        active = 5
        pass(SETTLE_MS)
        assertEquals(listOf(5), tapAnchor())
    }

    @Test
    fun draggingPausesFollowingForThreeSeconds() {
        drag(from = 0.8f, to = 0.4f)
        pass(SETTLE_MS)
        active = 11
        pass(SETTLE_MS)
        assertNotEquals(listOf(11), tapAnchor())

        // The pause is timed by the real clock, not by the looper these tests drive.
        Thread.sleep(RESUME_MS)
        pass(SETTLE_MS)
        assertEquals(listOf(11), tapAnchor())
    }

    /** Taps where the active line rests and returns the lines that tap asked to seek to. */
    private fun tapAnchor(holdMs: Long = 48): List<Int> {
        seeks.clear()
        val start = SystemClock.uptimeMillis()
        touch(MotionEvent.ACTION_DOWN, ANCHOR, start)
        pass(holdMs)
        // A resting finger still jitters, which is when a line that has slid away drops the tap.
        touch(MotionEvent.ACTION_MOVE, ANCHOR, start, nudge = 1f)
        pass(FRAME_MS)
        touch(MotionEvent.ACTION_UP, ANCHOR, start, nudge = 1f)
        pass(200)
        return seeks.toList()
    }

    private fun drag(from: Float, to: Float) {
        val start = SystemClock.uptimeMillis()
        touch(MotionEvent.ACTION_DOWN, from, start)
        repeat(10) {
            pass(FRAME_MS)
            touch(MotionEvent.ACTION_MOVE, from + (to - from) * (it + 1) / 10, start)
        }
        // Rest before lifting, so the list is not flung.
        pass(300)
        touch(MotionEvent.ACTION_MOVE, to, start)
        pass(FRAME_MS)
        touch(MotionEvent.ACTION_UP, to, start)
    }

    private fun touch(action: Int, height: Float, downTime: Long, nudge: Float = 0f) {
        val x = view.width / 2f + nudge
        val event = MotionEvent.obtain(downTime, SystemClock.uptimeMillis(), action, x, view.height * height, 0)
        event.source = InputDevice.SOURCE_TOUCHSCREEN
        view.dispatchTouchEvent(event)
        event.recycle()
    }

    /** Lets time pass a frame at a time, so animations run as they would on a screen. */
    private fun pass(ms: Long) {
        repeat((ms / FRAME_MS).toInt()) { shadowOf(Looper.getMainLooper()).idleFor(FRAME_MS, TimeUnit.MILLISECONDS) }
    }
}
