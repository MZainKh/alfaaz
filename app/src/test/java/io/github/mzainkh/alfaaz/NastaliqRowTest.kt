package io.github.mzainkh.alfaaz

import android.app.Application
import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.core.graphics.createBitmap
import io.github.mzainkh.alfaaz.lyrics.LyricLine
import io.github.mzainkh.alfaaz.ui.SyncedLyricsList
import org.junit.After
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
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowChoreographer
import java.time.Duration
import java.util.concurrent.TimeUnit

private const val FRAME_MS = 16L
private const val SETTLE_MS = 2_000L

/** Room every row keeps around its text for the blur, as for any lyric line. */
private const val BLUR_ROOM_DP = 12

/** A pixel this bright is part of a letter; the background is black. */
private const val INK = 60

/**
 * Nastaliq letters climb and hang far beyond an ordinary line. Each line's letters must keep clear of its
 * row's edges, where the blur layer would cut them off. Invented lines with tall and deep letters.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w400dp-h800dp-xhdpi")
class NastaliqRowTest {
    private val samples = listOf(
        "کیسے گزرے گی یہ رات",
        "یہ ایک آزمائشی سطر ہے",
        "لمبی گلیوں میں کھویا ہوا",
        "ٹھنڈی ہوا چلی ہے",
        // Long enough to wrap onto more lines, after shorter ones, so the row has to grow.
        "اسکرین پر لمبی سطر دیکھنے کے لیے ایک اور جملہ جو دو سطروں میں جاتا ہے",
    )
    private var line by mutableStateOf(samples.first())
    private lateinit var activity: ActivityController<ComponentActivity>

    @Before
    fun show() {
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(FRAME_MS))
        val app = RuntimeEnvironment.getApplication()
        shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app, ComponentActivity::class.java))
        activity = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        activity.get().setContent {
            BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
                // One line, and it's the active one, so nothing blurs it.
                SyncedLyricsList(listOf(LyricLine(0, line)), { 0 }, {}, null, 0, maxHeight, Modifier.fillMaxSize(), nastaliq = true)
            }
        }
        pass()
    }

    @After
    fun close() {
        activity.pause().stop().destroy()
        pass()
    }

    @Test
    fun lettersStayInsideTheirRow() {
        for (sample in samples) {
            line = sample
            pass()
            val row = rowBounds()
            val ink = inkBounds(draw())
            assertTrue("no letters drawn for $sample", ink != null)
            ink!!
            // Blurred lines spread their letters a little, and the blur layer cuts off whatever reaches its edge.
            val room = (BLUR_ROOM_DP * activity.get().resources.displayMetrics.density).toInt()
            val clear = listOf(ink.top - row.top, row.bottom - ink.bottom, ink.left - row.left, row.right - ink.right)
            assertTrue("$sample: letters $ink within $room px of row $row", clear.all { it >= room })
        }
    }

    private fun root(): ViewGroup = activity.get().findViewById<ViewGroup>(android.R.id.content).getChildAt(0) as ViewGroup

    /** The tappable row holding the line, in pixels on screen. */
    private fun rowBounds(): android.graphics.Rect {
        val owner = root().getChildAt(0) as RootForTest
        // The row may have grown for a longer line; lay it out before reading where it is.
        owner.measureAndLayoutForTest()
        val semantics = owner.semanticsOwner.unmergedRootSemanticsNode
        fun find(node: SemanticsNode): SemanticsNode? =
            node.takeIf { it.config.getOrNull(SemanticsProperties.Role) != null || it.config.contains(androidx.compose.ui.semantics.SemanticsActions.OnClick) }
                ?: node.children.firstNotNullOfOrNull { find(it) }
        val bounds = find(semantics)!!.boundsInRoot
        return android.graphics.Rect(bounds.left.toInt(), bounds.top.toInt(), bounds.right.toInt(), bounds.bottom.toInt())
    }

    private fun draw(): Bitmap {
        val view = root()
        return createBitmap(view.width, view.height).also { view.draw(Canvas(it)) }
    }

    /** The smallest box holding every lit pixel, or null if there are none. */
    private fun inkBounds(shot: Bitmap): android.graphics.Rect? {
        var top = Int.MAX_VALUE
        var bottom = -1
        var left = Int.MAX_VALUE
        var right = -1
        for (y in 0 until shot.height) for (x in 0 until shot.width) {
            if (android.graphics.Color.red(shot.getPixel(x, y)) > INK) {
                if (y < top) top = y
                bottom = y
                if (x < left) left = x
                if (x > right) right = x
            }
        }
        return if (bottom < 0) null else android.graphics.Rect(left, top, right + 1, bottom + 1)
    }

    private fun pass() {
        repeat((SETTLE_MS / FRAME_MS).toInt()) { shadowOf(Looper.getMainLooper()).idleFor(FRAME_MS, TimeUnit.MILLISECONDS) }
    }
}
