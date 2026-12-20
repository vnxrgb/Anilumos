package com.anilili.ui.watch.together

import org.junit.Assert.*
import org.junit.Test

class FloatingCommentTimingTest {
    @Test fun realElapsedTimeDeterminesPositionOnEveryRefreshRate() {
        val duration = floatingCommentDurationMillis(1000, 100)
        for (refreshRate in listOf(30, 60, 90, 120, 144)) {
            val frame = refreshRate * 3L
            val elapsed = frame * 1_000_000_000L / refreshRate
            assertEquals(3000f / duration, floatingCommentProgress(elapsed, duration), .00001f)
        }
    }

    @Test fun widerLinesGetMoreReadingTimeAtApproximatelyConstantSpeed() {
        val short = floatingCommentDurationMillis(1000, 100)
        val long = floatingCommentDurationMillis(1000, 850)
        assertEquals(7_150L, short)
        assertEquals(12_025L, long)
        assertTrue(long > short)
        assertEquals(1100.0 / short, 1850.0 / long, .0001)
        assertEquals(short, floatingCommentDurationMillis(2000, 200))
    }

    @Test fun handlesDroppedFramesWithoutOvershootOrNegativeProgress() {
        val duration = floatingCommentDurationMillis(1000, 100)
        assertEquals(0f, floatingCommentProgress(-5L, duration), 0f)
        assertEquals(.5f, floatingCommentProgress(duration * 500_000L, duration), .00001f)
        assertEquals(1f, floatingCommentProgress(duration * 1_000_000L, duration), 0f)
        assertEquals(1f, floatingCommentProgress(duration * 2_000_000L, duration), 0f)
        assertEquals(6_500L, floatingCommentDurationMillis(1000, 0))
        assertEquals(13_000L, floatingCommentDurationMillis(1000, 2000))
    }
}
