package com.anilili.data.library

import org.junit.Assert.*
import org.junit.Test

class ExplicitUnwatchTest {
    @Test fun staleRemoteCountDoesNotUndoManualCorrection() {
        val row = HistoryEntry(1, "Example", null, 5.0, provider = "auto", category = "sub",
            watchedEpisodes = setOf(1.0, 2.0, 3.0, 4.0), fromRemote = true)
        val corrected = requireNotNull(historyAfterEpisodeToggled(row, 4.0, false))
        assertFalse(corrected.fromRemote)
        val refreshed = historyAfterRemoteProgress(corrected, 4, 0L, 12) ?: corrected
        assertFalse(4.0 in refreshed.watchedEpisodes)
        assertEquals(setOf(4.0), refreshed.explicitlyUnwatched)
        val marked = requireNotNull(historyAfterEpisodeToggled(refreshed, 4.0, true))
        assertTrue(marked.explicitlyUnwatched.isEmpty())
        assertTrue(4.0 in marked.watchedEpisodes)
    }
}
