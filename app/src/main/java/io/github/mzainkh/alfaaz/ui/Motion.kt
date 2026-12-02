package io.github.mzainkh.alfaaz.ui

import kotlin.math.PI

/** One slow sway of the backdrop, there and back. */
internal const val BACKDROP_CYCLE_MS = 60_000L

/**
 * The backdrop redraws at most 20 times a second. It moves under 1 px a step even at the screen's corners,
 * so more would only cost battery.
 */
internal const val BACKDROP_FRAME_MS = 50L

/** A long gap between frames, such as the screen waking, moves it on by no more than one frame. */
private const val MAX_STEP_MS = BACKDROP_FRAME_MS * 2

/**
 * The backdrop drifts only while music plays, the screen is in front, and the phone's animations are on.
 * Otherwise it stands still where it is.
 */
internal fun backdropMoves(playing: Boolean, inFront: Boolean, animationsOn: Boolean) = playing && inFront && animationsOn

/** Where in its cycle the backdrop is after moving for [movedMs], as an angle from 0 up to 2π. */
internal fun backdropAngle(movedMs: Long): Float = (movedMs % BACKDROP_CYCLE_MS).toFloat() / BACKDROP_CYCLE_MS * 2 * PI.toFloat()

/** Counts only the time the backdrop has spent moving, so it carries on from where it stopped. */
internal class MotionClock {
    /** Time spent moving, as of the last frame that was drawn. */
    var movedMs = 0L
        private set

    private var lastMs: Long? = null

    /** A frame at [nowMs] while moving; true when enough time has passed for the backdrop to be redrawn. */
    fun frame(nowMs: Long): Boolean {
        val last = lastMs ?: run {
            lastMs = nowMs
            return false
        }
        val step = nowMs - last
        if (step < BACKDROP_FRAME_MS) return false
        movedMs += step.coerceAtMost(MAX_STEP_MS)
        lastMs = nowMs
        return true
    }

    /** The backdrop stopped; the time until it next moves is not counted. */
    fun stop() {
        lastMs = null
    }
}
