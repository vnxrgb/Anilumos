package com.anilili.ui.adaptive

import org.junit.Assert.assertEquals
import org.junit.Test

class TvHomeUpActionTest {
    @Test fun tapUpIsUnchanged() {
        assertEquals(TvHomeUpAction.PASS, tvHomeUpAction(false, 0, 0))
        assertEquals(TvHomeUpAction.PASS, tvHomeUpAction(true, 0, 120))
    }
    @Test fun holdActsOnceOnRelease() {
        assertEquals(TvHomeUpAction.CONSUME, tvHomeUpAction(false, 1, 250))
        assertEquals(TvHomeUpAction.CONSUME, tvHomeUpAction(false, 8, 900))
        assertEquals(TvHomeUpAction.TOP, tvHomeUpAction(true, 0, 900))
    }
    @Test fun holdWorksWithoutRepeatingRemoteAndCanceledPressDoesNotJump() {
        assertEquals(TvHomeUpAction.TOP, tvHomeUpAction(true, 0, 500))
        assertEquals(TvHomeUpAction.PASS, tvHomeUpAction(true, 0, 900, canceled = true))
    }
}
