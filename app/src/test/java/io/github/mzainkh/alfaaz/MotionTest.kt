package io.github.mzainkh.alfaaz

import io.github.mzainkh.alfaaz.ui.BACKDROP_CYCLE_MS
import io.github.mzainkh.alfaaz.ui.MotionClock
import io.github.mzainkh.alfaaz.ui.backdropAngle
import io.github.mzainkh.alfaaz.ui.backdropMoves
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI

class MotionTest {
    @Test
    fun movesOnlyWhilePlayingInFrontWithAnimationsOn() {
        assertTrue(backdropMoves(playing = true, inFront = true, animationsOn = true))
        assertFalse(backdropMoves(playing = false, inFront = true, animationsOn = true))
        assertFalse(backdropMoves(playing = true, inFront = false, animationsOn = true))
        assertFalse(backdropMoves(playing = true, inFront = true, animationsOn = false))
    }

    @Test
    fun redrawsNoMoreThanTwentyTimesASecond() {
        val clock = MotionClock()
        // A 120 Hz screen offers a frame every 8 ms.
        val redraws = (0..1000L step 8).count { clock.frame(it) }
        assertTrue("$redraws", redraws in 15..20)
    }

    @Test
    fun standsStillWhileStoppedAndCarriesOnFromThere() {
        val clock = MotionClock()
        (0..1000L step 50).forEach { clock.frame(it) }
        val before = clock.movedMs
        clock.stop()
        // Ten minutes paused, then moving again.
        clock.frame(600_000)
        assertEquals(before, clock.movedMs)
        clock.frame(600_050)
        assertEquals(before + 50, clock.movedMs)
    }

    @Test
    fun aLongGapMovesItOnByLittle() {
        val clock = MotionClock()
        clock.frame(0)
        clock.frame(5_000)
        assertTrue(clock.movedMs <= 100)
    }

    @Test
    fun theCycleJoinsUp() {
        assertEquals(0f, backdropAngle(0), 0f)
        assertEquals(PI.toFloat(), backdropAngle(BACKDROP_CYCLE_MS / 2), 1e-5f)
        assertEquals(backdropAngle(1_234), backdropAngle(BACKDROP_CYCLE_MS * 7 + 1_234), 0f)
    }
}
