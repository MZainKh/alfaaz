package io.github.mzainkh.alfaaz.ui

import android.animation.ValueAnimator
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.LongState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.preferredFrameRate
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import io.github.mzainkh.alfaaz.media.Artwork
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin

/** How much the backdrop's shade hides the art at the top and at the foot of the screen. */
internal const val BACKDROP_TOP = 0.7f
internal const val BACKDROP_BOTTOM = 0.85f

/** The art is a tiny blur, so drawing it at a quarter of the screen's resolution looks the same. */
private const val SHADER_SCALE = 4

/** Older phones drift the picture itself, enlarged enough that its edges never come into view. */
private const val DRIFT_ZOOM = 1.25f
private const val DRIFT_DEGREES = 4f
private const val DRIFT_SHIFT = 0.03f

/**
 * Android 13+: the blurred art, cropped to fill the screen, shown at 0.85 of that crop so there is room to
 * move; it sways a few degrees and ripples gently over [BACKDROP_CYCLE_MS]. Every movement is a whole
 * number of turns of `angle`, so the cycle joins up seamlessly. Faint noise hides banding in the dark.
 */
internal const val BACKDROP_SHADER = """
uniform shader art;
uniform float2 size;
uniform float2 artSize;
uniform float angle;

const float ZOOM = 0.85;
const float SWAY = 0.12;
const float RIPPLE = 0.04;
const float WAVES = 6.0;

float noise(float2 p) {
    return fract(sin(dot(p, float2(12.9898, 78.233))) * 43758.5453);
}

half4 main(float2 p) {
    float side = max(size.x, size.y);
    float scale = max(size.x / artSize.x, size.y / artSize.y) / ZOOM;
    float2 c = p - size * 0.5;
    float turn = SWAY * sin(angle);
    float2 n = float2(c.x * cos(turn) - c.y * sin(turn), c.x * sin(turn) + c.y * cos(turn)) / side;
    n += RIPPLE * float2(sin(n.y * WAVES + angle), cos(n.x * WAVES + 2.0 * angle));
    half4 color = art.eval(n * side / scale + artSize * 0.5);
    return half4(color.rgb + half3((noise(p) - 0.5) / 255.0), color.a);
}
"""

/** The album art blurred and darkened, so light text stays readable on any cover; it drifts while music plays. */
@Composable
fun Backdrop(art: Artwork?, playing: Boolean) {
    val moved = rememberMotion(backdropMoves(playing, rememberInFront(), rememberAnimationsOn()))
    val shade = MaterialTheme.colorScheme.surfaceContainerLowest
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainer)) {
        Crossfade(art, animationSpec = tween(600), label = "backdrop") { current ->
            if (current != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    ShadedArt(current.backdrop, moved)
                } else {
                    DriftingArt(current.backdrop, moved)
                }
            }
        }
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(0f to shade.copy(alpha = BACKDROP_TOP), 1f to shade.copy(alpha = BACKDROP_BOTTOM)),
            ),
        )
    }
}

/** Whether the screen is in front; the backdrop stops while it is covered or the phone is off. */
@Composable
private fun rememberInFront(): Boolean {
    val state by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    return state.isAtLeast(Lifecycle.State.RESUMED)
}

/** The phone's "Remove animations" setting, read again whenever the screen comes back. */
@Composable
internal fun rememberAnimationsOn(): Boolean {
    var on by remember { mutableStateOf(ValueAnimator.areAnimatorsEnabled()) }
    LifecycleResumeEffect(Unit) {
        on = ValueAnimator.areAnimatorsEnabled()
        onPauseOrDispose {}
    }
    return on
}

/**
 * Time spent moving, updated at most [BACKDROP_FRAME_MS] apart. Only drawing reads it, so the screen is
 * redrawn but never recomposed as it changes.
 */
@Composable
private fun rememberMotion(moving: Boolean): LongState {
    val clock = remember { MotionClock() }
    val moved = remember { mutableLongStateOf(clock.movedMs) }
    LaunchedEffect(moving) {
        clock.stop()
        while (moving) {
            val drew = withFrameMillis { now -> clock.frame(now).also { if (it) moved.longValue = clock.movedMs } }
            // Sleeps through most of the frames in between, rather than waking for every one.
            if (drew) delay(BACKDROP_FRAME_MS * 3 / 4)
        }
    }
    return moved
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun ShadedArt(image: Bitmap, moved: LongState) {
    val shader = remember(image) { backdropShader(image) }
    Box(
        Modifier.fillMaxSize().slow().shrunk(SHADER_SCALE).drawWithCache {
            val brush = ShaderBrush(shader)
            onDrawBehind {
                shader.setFloatUniform("size", size.width, size.height)
                shader.setFloatUniform("angle", backdropAngle(moved.longValue))
                drawRect(brush)
            }
        },
    )
}

/**
 * Tells Android 15+ that this layer only changes [BACKDROP_FRAME_MS] apart, so a moving backdrop doesn't
 * hold the screen at its highest refresh rate.
 */
private fun Modifier.slow(): Modifier = graphicsLayer().preferredFrameRate(1000f / BACKDROP_FRAME_MS)

/**
 * Lays the content out at 1/[factor] of the space and draws it in its own layer, enlarged by [factor] with
 * smoothing. The GPU then runs a full-screen effect on a fraction of the pixels; each step also redraws only
 * this layer, not the lyrics over it.
 */
private fun Modifier.shrunk(factor: Int): Modifier = layout { measurable, constraints ->
    val small = measurable.measure(
        Constraints.fixed((constraints.maxWidth + factor - 1) / factor, (constraints.maxHeight + factor - 1) / factor),
    )
    layout(constraints.maxWidth, constraints.maxHeight) {
        small.placeWithLayer(0, 0) {
            scaleX = factor.toFloat()
            scaleY = factor.toFloat()
            transformOrigin = TransformOrigin(0f, 0f)
            compositingStrategy = CompositingStrategy.Offscreen
        }
    }
}

/** The shader for [image], smoothed when enlarged and mirrored at its edges so no seam shows. */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
internal fun backdropShader(image: Bitmap): RuntimeShader = RuntimeShader(BACKDROP_SHADER).apply {
    val art = BitmapShader(image, Shader.TileMode.MIRROR, Shader.TileMode.MIRROR)
    art.filterMode = BitmapShader.FILTER_MODE_LINEAR
    setInputShader("art", art)
    setFloatUniform("artSize", image.width.toFloat(), image.height.toFloat())
}

@Composable
private fun DriftingArt(image: Bitmap, moved: LongState) {
    Image(
        remember(image) { image.asImageBitmap() },
        contentDescription = null,
        modifier = Modifier.fillMaxSize().slow().graphicsLayer {
            val angle = backdropAngle(moved.longValue)
            scaleX = DRIFT_ZOOM
            scaleY = DRIFT_ZOOM
            rotationZ = DRIFT_DEGREES * sin(angle)
            translationX = size.width * DRIFT_SHIFT * sin(angle)
            translationY = size.height * DRIFT_SHIFT * cos(angle)
        },
        contentScale = ContentScale.Crop,
        filterQuality = FilterQuality.High,
    )
}
