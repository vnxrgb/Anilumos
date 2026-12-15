package com.anilili.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LumosMotionTest {
    @Test fun orbitStartsAtOriginalBrandDot() {
        val p = lumosOrbitPosition(0f, 0f)
        assertEquals(90f, p.x, .001f)
        assertEquals(104f, p.y, .001f)
    }

    @Test fun emergenceMeetsOrbitWithoutJump() {
        val a = lumosOrbitPosition(.99999f, 0f)
        val b = lumosOrbitPosition(1f, 0f)
        assertEquals(a.x, b.x, .001f)
        assertEquals(a.y, b.y, .001f)
    }

    @Test fun orbitCompletesSeamlessRevolution() {
        val a = lumosOrbitPosition(1f, 0f)
        val b = lumosOrbitPosition(1f, 1f)
        assertEquals(a.x, b.x, .001f)
        assertEquals(a.y, b.y, .001f)
    }

    @Test fun orbitReturnStartsAtCurrentPositionAndRestoresExactBrandDot() {
        for (emergence in listOf(0f, .4f, 1f)) {
            for (turn in listOf(0f, .17f, .5f, .91f, 1f)) {
                val start = lumosOrbitPosition(emergence, turn)
                assertEquals(start, lumosReturnPosition(emergence, turn, 0f))
                val end = lumosReturnPosition(emergence, turn, 1f)
                assertEquals(90f, end.x, .001f)
                assertEquals(104f, end.y, .001f)
            }
        }
    }

    @Test fun revealPhaseStaysBounded() {
        assertEquals(0f, lumosPhase(0f, .2f, .7f), .001f)
        assertEquals(1f, lumosPhase(1f, .2f, .7f), .001f)
        assertTrue(lumosPhase(.4f, .2f, .7f) in 0f..1f)
    }
}
