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

/** The most a white pixel may keep of its brightness behind the bar, times and buttons. */
private const val SHOWS_THROUGH = 0.03f

/** The controls are laid over the lyrics, so their background has to hide the words behind them. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w400dp-h800dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PanelScrimTest {
    @Test
    fun nothingShowsThroughBehindTheControls() {
        val shot = draw()
        val top = shot.height - PANEL_DP
        for (y in top + BAR_DP until shot.height) {
            val left = brightness(shot.getPixel(4, y))
            assertTrue("$left at $y", left <= SHOWS_THROUGH)
        }
        // The fade starts from nothing, so there is no edge across the lyrics.
        assertTrue(brightness(shot.getPixel(4, top)) > 0.9f)
    }

    /** A white screen, standing in for the brightest lyrics, with the controls' background over its foot. */
    private fun draw(): Bitmap {
        val app = RuntimeEnvironment.getApplication()
        shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app, ComponentActivity::class.java))
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        activity.get().setContent {
            Box(Modifier.fillMaxSize().background(Color.White)) {
                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(PANEL_DP.dp).panelBackground())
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

    private fun brightness(pixel: Int) = Argb.red(pixel) / 255f
}
