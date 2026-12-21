package com.sanjog.pdfscrollreader

import com.sanjog.pdfscrollreader.ui.fragment.pdfviewer.PlaybackClock
import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackClockTest {
    @Test fun countInIsIncludedInFourFifteen() {
        val clock = PlaybackClock(3, false)
        assertEquals(3, clock.countdown)
        assertEquals(0, clock.step(2999, 25200f, 255))
        assertEquals(1, clock.countdown)
        assertEquals(10, clock.step(101, 25200f, 255))
        assertEquals(0, clock.countdown)
        assertEquals(25190, clock.step(251900, 25200f, 255))
    }

    @Test fun resumeKeepsPaceWithoutRepeatingCountIn() {
        val clock = PlaybackClock(3, true)
        assertEquals(0, clock.countdown)
        assertEquals(100, clock.step(1000, 25200f, 255))
    }

    @Test fun immediateStartAndUnevenFramesKeepFractionalPixels() {
        val clock = PlaybackClock(0, false)
        assertEquals(0, clock.step(0, 1000f, 10))
        assertEquals(0, clock.step(7, 1000f, 10))
        assertEquals(1, clock.step(7, 1000f, 10))
        assertEquals(3, clock.step(27, 1000f, 10))
    }

    @Test fun noMovementOrCountdownWithoutLayout() {
        val clock = PlaybackClock(5, false)
        assertEquals(0, clock.step(3000, 0f, 10))
        assertEquals(5, clock.countdown)
        assertEquals(1000, clock.step(10000, 1000f, 10))
    }
}
