package com.anilili.data.remote

import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class FlixcloudBridgeTest {

    @Test fun `timed out probe is unavailable and has no stream`() {
        val result = FlixcloudProbeResult.timeout()
        assertTrue(result.unavailable)
        assertTrue(result.timedOut)
        assertNull(result.stream)
    }

    @Test fun `HTTP errors are unavailable even when failure flag is absent`() {
        assertTrue(FlixcloudProbeResult(httpStatus = 404).unavailable)
        assertTrue(FlixcloudProbeResult(httpStatus = 403).unavailable)
        assertTrue(FlixcloudProbeResult(failed = true).unavailable)
        assertFalse(FlixcloudProbeResult(stream = FlixcloudResolvedStream("https://example.test/fixture.m3u8", null)).unavailable)
    }

    @Test
    fun `resolver blocks hidden playback before provider scripts run`() {
        assertTrue(FLIXCLOUD_EARLY_PLAYBACK_GUARD_JS.contains("HTMLMediaElement.prototype"))
        assertTrue(FLIXCLOUD_EARLY_PLAYBACK_GUARD_JS.contains("media.play = function()"))
        assertTrue(FLIXCLOUD_EARLY_PLAYBACK_GUARD_JS.contains("return Promise.resolve()"))
        assertTrue(FLIXCLOUD_EARLY_PLAYBACK_GUARD_JS.contains("video.muted = true"))
        assertTrue(FLIXCLOUD_EARLY_PLAYBACK_GUARD_JS.contains("video.pause()"))
        assertTrue(FLIXCLOUD_EARLY_PLAYBACK_GUARD_JS.contains("MutationObserver"))
    }
}
