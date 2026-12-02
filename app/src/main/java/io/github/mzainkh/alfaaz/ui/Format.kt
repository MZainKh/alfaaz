package io.github.mzainkh.alfaaz.ui

import java.util.Locale

/** `m:ss`, or `h:mm:ss` from an hour up. Negative times count as zero. */
fun formatTime(ms: Long): String {
    val total = ms.coerceAtLeast(0) / 1000
    val hours = total / 3600
    val minutes = total / 60 % 60
    val seconds = total % 60
    return if (hours > 0) {
        String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.ROOT, "%d:%02d", minutes, seconds)
    }
}

/**
 * How far to scroll so an item's middle sits [fraction] of the way down the viewport. Offsets are in
 * the list's own coordinates, where the viewport spans [viewportStart] to [viewportEnd].
 */
fun anchorDelta(itemOffset: Int, itemSize: Int, viewportStart: Int, viewportEnd: Int, fraction: Float): Float =
    itemOffset + itemSize / 2f - (viewportStart + (viewportEnd - viewportStart) * fraction)

enum class NowPlayingLayout { SINGLE, TWO_PANE }

/** Side by side on wide windows (tablets, unfolded phones) and on phones turned sideways. */
fun nowPlayingLayout(widthDp: Float, heightDp: Float): NowPlayingLayout =
    if (widthDp >= 600f || (widthDp > heightDp && heightDp < 480f)) NowPlayingLayout.TWO_PANE else NowPlayingLayout.SINGLE

/** Controls stay up unless synced lyrics are playing and nobody needs the controls in view. */
fun controlsPinned(playing: Boolean, synced: Boolean, touchExploration: Boolean): Boolean =
    !playing || !synced || touchExploration

/** While a back swipe previews Now Playing, Settings shrinks to this size. */
const val PREVIEW_SCALE = 0.9f

/** Settings' size [progress] of the way through a back swipe, from full size down to [PREVIEW_SCALE]. */
fun previewScale(progress: Float): Float = 1f - (1f - PREVIEW_SCALE) * progress.coerceIn(0f, 1f)

/**
 * How far Settings moves [progress] of the way through a back swipe: with the finger, away from the edge
 * the swipe started at, up to [maxShiftPx]. Screen edges are physical, so right-to-left languages are the same.
 */
fun previewShift(progress: Float, fromLeftEdge: Boolean, maxShiftPx: Float): Float =
    (if (fromLeftEdge) 1f else -1f) * maxShiftPx * progress.coerceIn(0f, 1f)

/**
 * Which way a page slides in after a tap: 1 from the right, -1 from the left. Settings comes in from the
 * end of the line and leaves towards it, so right-to-left languages slide the other way.
 */
fun slideSign(toSettings: Boolean, rtl: Boolean): Int = (if (toSettings) 1 else -1) * (if (rtl) -1 else 1)
