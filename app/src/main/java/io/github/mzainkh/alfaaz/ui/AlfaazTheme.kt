package io.github.mzainkh.alfaaz.ui

import android.os.Build
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.materialkolor.DynamicMaterialExpressiveTheme
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamicColorScheme
import com.materialkolor.dynamiccolor.ColorSpec

/** The colour the screens are built from when there is no wallpaper colour or album art to use. */
internal val DefaultSeed = Color(0xFFFFD54F)

/** Keeps the art's own hue and strength, as other players do, rather than a softened tint of it. */
private val ArtStyle = PaletteStyle.Content

/** The 2025 colour rules that go with Material 3 Expressive; set here so the theme and its tests agree. */
private val Spec = ColorSpec.SpecVersion.SPEC_2025

/** The dark scheme the now-playing screen uses for a song whose art has [seed] as its main colour. */
internal fun artColorScheme(seed: Color): ColorScheme = dynamicColorScheme(seedColor = seed, isDark = true, style = ArtStyle, specVersion = Spec)

/** Always dark: the now-playing screen sits on darkened album art, and settings match it. */
@Composable
fun AlfaazTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val colors = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        dynamicDarkColorScheme(context)
    } else {
        remember { dynamicColorScheme(seedColor = DefaultSeed, isDark = true, specVersion = Spec) }
    }
    MaterialExpressiveTheme(colorScheme = colors, motionScheme = MotionScheme.expressive(), content = content)
}

/** Colours built from the album art's [seed], easing from one song's colours to the next. */
// MaterialKolor marks its expressive theme experimental; only the colours and motion are used from it.
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ArtTheme(seed: Color, content: @Composable () -> Unit) {
    DynamicMaterialExpressiveTheme(
        seedColor = seed,
        motionScheme = MotionScheme.expressive(),
        isDark = true,
        style = ArtStyle,
        specVersion = Spec,
        animate = true,
        content = content,
    )
}
