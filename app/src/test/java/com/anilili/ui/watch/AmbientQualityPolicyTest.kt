package com.anilili.ui.watch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AmbientQualityPolicyTest {
    @Test fun immersiveUpdatesMoreOftenButRespectsHardwareBudget() {
        assertEquals(100L, ambientSampleInterval(false, false, false))
        assertTrue(ambientSampleInterval(true, false, false) > ambientSampleInterval(false, false, false))
        assertTrue(ambientSampleInterval(false, true, false) > ambientSampleInterval(false, false, false))
        assertTrue(ambientSampleInterval(true, true, true) > ambientSampleInterval(false, true, true))
    }

    @Test fun sceneLegibilityOnlyLimitsLightingWhenNeeded() {
        assertEquals(.75f, immersiveAmbientAlpha(.75f, 0f), .00001f)
        assertEquals(.5f, immersiveAmbientAlpha(.75f, .5f), .00001f)
        assertEquals(0f, immersiveAmbientAlpha(0f, .5f), .00001f)
    }

    @Test fun pageGeometryIncludesInsetAndSupportsWideWatch() {
        assertTrue(AmbientPageGeometry(1080, 2340, 0, 90, 1080, 697).valid)
        assertTrue(AmbientPageGeometry(1280, 800, 0, 24, 768, 800).valid)
        assertTrue(!AmbientPageGeometry(0, 0, 0, 0, 0, 0).valid)
        assertTrue(!AmbientPageGeometry(1080, 2340, 0, 90, 1200, 697).valid)
    }
}
