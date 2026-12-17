package com.anilili.ui.adaptive

import org.junit.Assert.*
import org.junit.Test

class TabletLayoutPolicyTest {
    @Test fun watchOnlySplitsWideTabletWindows() {
        assertTrue(tabletWatchTwoPane(1100f, 720f, true))
        assertFalse(tabletWatchTwoPane(800f, 1100f, true))
        assertFalse(tabletWatchTwoPane(650f, 450f, true))
        assertFalse(tabletWatchTwoPane(1100f, 300f, true))
        assertFalse(tabletWatchTwoPane(1100f, 720f, false))
    }

    @Test fun episodeGridFitsSidePaneInsteadOfFullWindow() {
        assertEquals(3, tabletEpisodeColumns(210f))
        assertEquals(6, tabletEpisodeColumns(440f))
        assertEquals(6, tabletEpisodeColumns(1000f))
    }
}
