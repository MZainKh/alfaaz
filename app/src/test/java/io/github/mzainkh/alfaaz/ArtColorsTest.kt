package io.github.mzainkh.alfaaz

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import io.github.mzainkh.alfaaz.media.luminance
import io.github.mzainkh.alfaaz.ui.BACKDROP_TOP
import io.github.mzainkh.alfaaz.ui.DefaultSeed
import io.github.mzainkh.alfaaz.ui.artColorScheme
import org.junit.Assert.assertTrue
import org.junit.Test

/** Whatever colour the art gives, the now-playing screen's own text and controls stay readable. */
class ArtColorsTest {
    private val seeds = mapOf(
        "black" to Color.Black,
        "white" to Color.White,
        "yellow" to Color(0xFFFFEB3B),
        "grey" to Color(0xFF808080),
        "teal" to Color(0xFF008080),
        "navy" to Color(0xFF101040),
        "red" to Color(0xFFE52D27),
        "default" to DefaultSeed,
    )

    private fun contrast(a: Color, b: Color): Double {
        val (light, dark) = listOf(luminance(a.toArgb()), luminance(b.toArgb())).sortedDescending()
        return (light + 0.05) / (dark + 0.05)
    }

    private fun check(minimum: Double, what: String, measure: (androidx.compose.material3.ColorScheme) -> Double) {
        for ((name, seed) in seeds) {
            val ratio = measure(artColorScheme(seed))
            assertTrue("$what on $name art: %.2f".format(ratio), ratio >= minimum)
        }
    }

    @Test
    fun textBehindTheControlsIsEasyToRead() {
        check(7.0, "title") { contrast(it.onSurface, it.surfaceContainerLowest) }
        check(7.0, "details") { contrast(it.onSurfaceVariant, it.surfaceContainerLowest) }
    }

    @Test
    fun playButtonIconStandsOut() = check(4.5, "play icon") { contrast(it.onPrimary, it.primary) }

    /** Previous, next and the timing buttons are tonal. */
    @Test
    fun tonalButtonsAreEasyToRead() = check(4.5, "tonal button") { contrast(it.onSecondaryContainer, it.secondaryContainer) }

    @Test
    fun progressBarStandsOut() = check(3.0, "progress") { contrast(it.primary, it.surfaceContainerLowest) }

    /** The song name sits at the top, where the shade is lightest; white art there is the worst case. */
    @Test
    fun songNameReadsOverTheBrightestArt() {
        fun top(scheme: androidx.compose.material3.ColorScheme) =
            scheme.surfaceContainerLowest.copy(alpha = BACKDROP_TOP).compositeOver(Color.White)
        check(4.5, "title over white art") { contrast(it.onSurface, top(it)) }
        check(3.0, "details over white art") { contrast(it.onSurfaceVariant, top(it)) }
    }

    /** The backdrop moves but keeps the art's brightness, so the lightest place it can reach is the same. */
    @Test
    fun lyricsReadOverTheBrightestArt() {
        val top = { scheme: androidx.compose.material3.ColorScheme ->
            scheme.surfaceContainerLowest.copy(alpha = BACKDROP_TOP).compositeOver(Color.White)
        }
        check(4.5, "lyrics over white art") { contrast(Color.White, top(it)) }
    }
}
