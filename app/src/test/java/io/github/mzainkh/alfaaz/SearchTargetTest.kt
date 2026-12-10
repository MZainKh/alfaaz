package io.github.mzainkh.alfaaz

import android.app.Application
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.mzainkh.alfaaz.ui.rememberSearchTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The lyrics search opens only when asked for, never again by itself when a song comes back. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class SearchTargetTest {
    private var song by mutableStateOf<String?>("a")
    private lateinit var target: MutableState<String?>

    private fun show() {
        Robolectric.buildActivity(ComponentActivity::class.java).setup().get().setContent {
            target = rememberSearchTarget(song)
        }
        idle()
    }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    @Test
    fun staysOpenForTheSameSong() {
        show()
        target.value = "a"
        idle()
        assertEquals("a", target.value)
    }

    @Test
    fun aSongThatComesBackDoesNotReopenTheSearch() {
        show()
        target.value = "a"
        idle()
        song = "b"
        idle()
        song = "a"
        idle()
        assertNull(target.value)
    }
}
