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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import io.github.mzainkh.alfaaz.ui.ArtTheme
import io.github.mzainkh.alfaaz.ui.panelBackground
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import android.graphics.Color as Argb

private const val PANEL_DP = 220

/** The progress bar starts this far down the controls, below their empty top edge. */
private const val BAR_DP = 40

/** The most a pixel behind the bar, times and buttons may change between white and black lyrics. */
private const val SHOWS_THROUGH = 0.03f

/** A bright, strongly coloured art, so the panel takes a strong tint. */
private val ArtSeed = Color(0xFFFFEB3B)

/** The controls are laid over the lyrics, so their background has to hide the words behind them. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w400dp-h800dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PanelScrimTest {
    @Test
    fun nothingShowsThroughBehindTheControls() {
        val overWhite = draw(Color.White)
        val overBlack = draw(Color.Black)
        val top = overWhite.height - PANEL_DP
        for (y in top + BAR_DP until overWhite.height) {
            val difference = difference(overWhite.getPixel(4, y), overBlack.getPixel(4, y))
            assertTrue("$difference at $y", difference <= SHOWS_THROUGH)
        }
        // The fade starts from nothing, so there is no edge across the lyrics.
        assertTrue(difference(overWhite.getPixel(4, top), Argb.WHITE) < 0.1f)
    }

    /** A screen of [lyrics] colour, standing in for the lyrics, with the controls' background over its foot. */
    private fun draw(lyrics: Color): Bitmap {
        val app = RuntimeEnvironment.getApplication()
        shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app, ComponentActivity::class.java))
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        activity.get().setContent {
            ArtTheme(ArtSeed) {
                Box(Modifier.fillMaxSize().background(lyrics)) {
                    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(PANEL_DP.dp).panelBackground())
                }
            }
        }
        shadowOf(Looper.getMainLooper()).idle()
        val view = activity.get().findViewById<ViewGroup>(android.R.id.content).getChildAt(0)
        val shot = createBitmap(view.width, view.height)
        view.draw(Canvas(shot))
        activity.pause().stop().destroy()
        shadowOf(Looper.getMainLooper()).idle()
        return shot
    }

    /** The largest gap in any colour channel, from 0 to 1. */
    private fun difference(a: Int, b: Int) = maxOf(
        kotlin.math.abs(Argb.red(a) - Argb.red(b)),
        kotlin.math.abs(Argb.green(a) - Argb.green(b)),
        kotlin.math.abs(Argb.blue(a) - Argb.blue(b)),
    ) / 255f
}
