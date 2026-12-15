package com.anilili.data

import org.junit.Assert.*
import org.junit.Test

class ProviderDiagnosticsTest {
    @Test fun catalogueAndSourceSuccessNeverImplyPlayback() {
        ProviderDiagnostics.begin(981)
        ProviderDiagnostics.record(981, "fixture", ProviderStage.CATALOGUE, "SUB 12")
        ProviderDiagnostics.record(981, "fixture", ProviderStage.SOURCE, "1 source")
        assertNull(ProviderDiagnostics.state.value.rows.getValue("fixture").playback)
        ProviderDiagnostics.record(981, "fixture", ProviderStage.PLAYBACK, "stalled")
        assertEquals("stalled", ProviderDiagnostics.state.value.rows.getValue("fixture").playback)
    }

    @Test fun previousTitleCannotPolluteCurrentEvidence() {
        ProviderDiagnostics.begin(982)
        ProviderDiagnostics.record(982, "fixture", ProviderStage.SOURCE, "1 source")
        ProviderDiagnostics.begin(983)
        ProviderDiagnostics.record(982, "fixture", ProviderStage.PLAYBACK, "progress")
        assertTrue(ProviderDiagnostics.state.value.rows.isEmpty())
    }

    @Test fun failureDoesNotExposeUrl() {
        assertEquals("HTTP 403", providerDiagnosticFailure(java.io.IOException("HTTP 403 https://example.test/private?token=secret")))
    }
}
