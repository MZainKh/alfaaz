package io.github.mzainkh.alfaaz

import io.github.mzainkh.alfaaz.ui.NowPlayingLayout.SINGLE
import io.github.mzainkh.alfaaz.ui.NowPlayingLayout.TWO_PANE
import io.github.mzainkh.alfaaz.ui.anchorDelta
import io.github.mzainkh.alfaaz.ui.controlsPinned
import io.github.mzainkh.alfaaz.ui.formatOffset
import io.github.mzainkh.alfaaz.ui.formatRemaining
import io.github.mzainkh.alfaaz.ui.formatTime
import io.github.mzainkh.alfaaz.ui.leftToRight
import io.github.mzainkh.alfaaz.ui.nowPlayingLayout
import io.github.mzainkh.alfaaz.ui.previewScale
import io.github.mzainkh.alfaaz.ui.previewShift
import io.github.mzainkh.alfaaz.ui.slideSign
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class FormatTest {
    @Test
    fun formatsPlaybackTimes() {
        assertEquals("0:00", formatTime(-5))
        assertEquals("0:09", formatTime(9_999))
        assertEquals("3:05", formatTime(185_000))
        assertEquals("1:02:03", formatTime(3_723_000))
    }

    @Test
    fun bringsItemsToTheAnchor() {
        // Viewport 0..1000: an item at 0..100 must move up by 450 to be centred.
        assertEquals(-450f, anchorDelta(0, 100, 0, 1_000, 0.5f))
        assertEquals(250f, anchorDelta(700, 100, 0, 1_000, 0.5f))
        // A top content padding of 300 puts the anchor, 30% down, at offset 0.
        assertEquals(0f, anchorDelta(-50, 100, -300, 700, 0.3f), 0.001f)
    }

    @Test
    fun picksTwoPanesForWideOrSidewaysWindows() {
        assertEquals(SINGLE, nowPlayingLayout(412f, 915f)) // phone, upright
        assertEquals(TWO_PANE, nowPlayingLayout(915f, 412f)) // phone, sideways
        assertEquals(TWO_PANE, nowPlayingLayout(600f, 960f)) // small tablet or unfolded phone
        assertEquals(SINGLE, nowPlayingLayout(412f, 440f)) // half of a split screen
        assertEquals(SINGLE, nowPlayingLayout(599f, 900f))
    }

    @Test
    fun hidesControlsOnlyWhileSyncedLyricsPlay() {
        assertEquals(false, controlsPinned(playing = true, synced = true, touchExploration = false))
        assertEquals(true, controlsPinned(playing = false, synced = true, touchExploration = false))
        assertEquals(true, controlsPinned(playing = true, synced = false, touchExploration = false))
        assertEquals(true, controlsPinned(playing = true, synced = true, touchExploration = true))
    }

    @Test
    fun backSwipeShrinksSettingsToNinetyPercent() {
        assertEquals(1f, previewScale(0f), 0f)
        assertEquals(0.95f, previewScale(0.5f), 1e-6f)
        assertEquals(0.9f, previewScale(1f), 1e-6f)
        // The system never reports past the ends, but the size stays between them anyway.
        assertEquals(0.9f, previewScale(1.4f), 1e-6f)
        assertEquals(1f, previewScale(-0.2f), 0f)
    }

    @Test
    fun backSwipeMovesSettingsWithTheFinger() {
        assertEquals(0f, previewShift(0f, fromLeftEdge = true, maxShiftPx = 46f), 0f)
        // From the left edge the finger moves right, and so does Settings; from the right edge, left.
        assertEquals(46f, previewShift(1f, fromLeftEdge = true, maxShiftPx = 46f), 0f)
        assertEquals(-46f, previewShift(1f, fromLeftEdge = false, maxShiftPx = 46f), 0f)
        assertEquals(23f, previewShift(0.5f, fromLeftEdge = true, maxShiftPx = 46f), 1e-6f)
    }

    @Test
    fun tapsSlideSettingsInFromTheEndOfTheLine() {
        // Left to right: Settings comes in from the right and goes back out to the right.
        assertEquals(1, slideSign(toSettings = true, rtl = false))
        assertEquals(-1, slideSign(toSettings = false, rtl = false))
        // Right to left: the other way round.
        assertEquals(-1, slideSign(toSettings = true, rtl = true))
        assertEquals(1, slideSign(toSettings = false, rtl = true))
    }

    @Test
    fun remainingTimeKeepsItsMinusInFront() {
        val minus = Char(0x2212)
        assertEquals(leftToRight("${minus}3:20"), formatRemaining(200_000))
        // Wrapped so a right-to-left line can't move the minus to the end.
        assertEquals(Char(0x202A), formatRemaining(0).first())
        assertEquals(Char(0x202C), formatRemaining(0).last())
    }

    @Test
    fun offsetUsesLatinDigitsInEveryLanguage() {
        val minus = Char(0x2212)
        val before = Locale.getDefault()
        try {
            for (tag in listOf("en", "ur", "ar", "ar-EG", "fa")) {
                Locale.setDefault(Locale.forLanguageTag(tag))
                assertEquals(leftToRight("+0.0"), formatOffset(0))
                assertEquals(leftToRight("+0.5"), formatOffset(500))
                assertEquals(leftToRight("${minus}1.5"), formatOffset(-1_500))
                assertEquals(leftToRight("+12.3"), formatOffset(12_340))
                assertEquals(leftToRight("${minus}0.1"), formatOffset(-60))
            }
        } finally {
            Locale.setDefault(before)
        }
    }
}
