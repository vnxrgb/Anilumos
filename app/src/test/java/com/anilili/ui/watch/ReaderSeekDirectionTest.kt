package com.anilili.ui.watch

import org.junit.Assert.assertEquals
import org.junit.Test

class ReaderSeekDirectionTest {
    @Test fun rtlMirrorsTouchWithoutChangingLogicalProgress() {
        assertEquals(0L, seekTargetOnInsetTrackMs(seekPointerX(90f, 100f, true), 100f, 10f, 1000L))
        assertEquals(1000L, seekTargetOnInsetTrackMs(seekPointerX(10f, 100f, true), 100f, 10f, 1000L))
        assertEquals(250L, seekTargetOnInsetTrackMs(seekPointerX(30f, 100f, false), 100f, 10f, 1000L))
    }
}
