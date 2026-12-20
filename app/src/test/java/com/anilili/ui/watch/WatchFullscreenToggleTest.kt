package com.anilili.ui.watch

import org.junit.Assert.*
import org.junit.Test

class WatchFullscreenToggleTest {
    @Test fun portraitDockExpandsThenRestoresPreviousLayout() {
        val expand = watchFullscreenToggle(false, true, "ROOM", null, false)
        assertTrue(expand.fullscreen)
        assertTrue(expand.closePanel)
        assertFalse(expand.reopenPanel)
        val exit = watchFullscreenToggle(true, false, "ROOM", expand.returnRoom, expand.returnFullscreen)
        assertFalse(exit.fullscreen)
        assertTrue(exit.reopenPanel)
        assertNull(exit.returnRoom)
    }

    @Test fun landscapeDockExpandsEvenWithAnExistingFullscreenOrientationLease() {
        val expand = watchFullscreenToggle(true, true, "ROOM", null, false)
        assertTrue(expand.fullscreen)
        assertTrue(expand.closePanel)
        val exit = watchFullscreenToggle(true, false, "ROOM", expand.returnRoom, expand.returnFullscreen)
        assertTrue(exit.fullscreen)
        assertTrue(exit.reopenPanel)
    }

    @Test fun endedOrChangedRoomDoesNotReopen() {
        for (code in listOf("", "OTHER")) {
            val exit = watchFullscreenToggle(true, false, code, "ROOM", true)
            assertFalse(exit.fullscreen)
            assertFalse(exit.reopenPanel)
            assertNull(exit.returnRoom)
        }
    }

    @Test fun ordinaryFullscreenAndUnjoinedLobbyStillWork() {
        assertTrue(watchFullscreenToggle(false, false, "", null, false).fullscreen)
        assertFalse(watchFullscreenToggle(true, false, "", null, false).fullscreen)
        val expand = watchFullscreenToggle(false, true, "", null, false)
        assertTrue(expand.closePanel)
        assertTrue(expand.fullscreen)
        assertNull(expand.returnRoom)
    }
}
