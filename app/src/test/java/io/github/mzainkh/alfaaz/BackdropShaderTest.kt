package io.github.mzainkh.alfaaz

import android.app.Application
import android.graphics.Color
import androidx.core.graphics.createBitmap
import io.github.mzainkh.alfaaz.ui.backdropAngle
import io.github.mzainkh.alfaaz.ui.backdropShader
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The moving backdrop's shader compiles, and has the inputs the screen sets on it; a mistake in either
 * throws. Robolectric can't draw runtime shaders, so how it looks is checked on a phone.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class BackdropShaderTest {
    @Test
    fun compilesWithTheInputsTheScreenSets() {
        val shader = backdropShader(createBitmap(32, 32).apply { eraseColor(Color.rgb(0, 128, 128)) })
        shader.setFloatUniform("size", 1080f, 2340f)
        shader.setFloatUniform("angle", backdropAngle(15_000))
    }
}
