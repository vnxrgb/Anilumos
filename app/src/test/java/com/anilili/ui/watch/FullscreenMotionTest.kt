package com.anilili.ui.watch

import androidx.compose.ui.unit.IntSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FullscreenMotionTest {
    @Test fun phoneExpandsAndReturnsToInlineBounds() {
        val window = IntSize(400, 800)
        val inline = inlineWatchPlayerSize(window.width, window.height, false)
        assertEquals(IntSize(400, 225), inline)
        assertEquals(inline, fullscreenPlayerSize(inline, window, 0f))
        assertEquals(window, fullscreenPlayerSize(inline, window, 1f))
        val half = fullscreenPlayerSize(inline, window, .5f)
        assertTrue(half.height > inline.height && half.height < window.height)
    }

    @Test fun landscapeTabletExpandsFromSidePane() {
        val window = IntSize(1200, 800)
        val inline = inlineWatchPlayerSize(window.width, window.height, true)
        assertEquals(IntSize(720, 800), inline)
        assertEquals(IntSize(960, 800), fullscreenPlayerSize(inline, window, .5f))
        assertEquals(window, fullscreenPlayerSize(inline, window, 1f))
    }

    @Test fun detailFadeAndBoundsRemainValidAfterRotation() {
        val window = IntSize(800, 400)
        val inline = inlineWatchPlayerSize(window.width, window.height, false)
        assertTrue(inline.height <= window.height)
        assertEquals(window, fullscreenPlayerSize(inline, window, 2f))
        assertEquals(1f, fullscreenDetailAlpha(0f), .001f)
        assertEquals(0f, fullscreenDetailAlpha(1f), .001f)
    }
}
