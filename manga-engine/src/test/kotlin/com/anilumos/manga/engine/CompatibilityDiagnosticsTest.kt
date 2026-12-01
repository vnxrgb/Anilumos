package com.anilumos.manga.engine
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.*
import org.junit.Test
class CompatibilityDiagnosticsTest {
    @Test fun configuredRedirectOnly() {
        val scope = SourceScope("test", setOf("example.org", "cdn.example.org", "other.example.org"), imageRedirectHosts = setOf("cdn.example.org"))
        val from = "https://example.org/page".toHttpUrl()
        assertEquals("cdn.example.org", PageDelivery.redirectTarget(scope, from, "https://cdn.example.org/page").host)
        assertThrows(SourceScopeException::class.java) { PageDelivery.redirectTarget(scope, from, "https://other.example.org/page") }
    }
    @Test fun classificationsDoNotExposeRawErrors() {
        val error = compatibilityFailure(ProbeStage.PAGE_DOWNLOAD, SourceScopeException())
        assertEquals("HOST_SCOPE", error.reason)
        assertEquals("PAGE_DOWNLOAD", error.stage)
        assertEquals("RATE_LIMIT", compatibilityFailure(ProbeStage.SELECT_TITLE, ProviderAccessException(429)).reason)
        assertEquals("BROWSER_EXECUTION", compatibilityFailure(ProbeStage.DETAILS, ProviderFeatureException(UnsupportedFeature.BROWSER_EXECUTION)).reason)
    }
    @Test fun transientImageFailuresOnlyAreRetried() {
        assertTrue(PageDelivery.retryable(java.net.SocketTimeoutException()))
        assertTrue(PageDelivery.retryable(java.net.ConnectException()))
        for (code in listOf(502, 503, 504)) {
            assertTrue(PageDelivery.retryable(ProviderCompatibilityException("IMAGE_HTTP_ERROR", "PAGE_DOWNLOAD", code)))
        }
        for (code in listOf(401, 403, 404, 429, 451)) {
            assertFalse(PageDelivery.retryable(ProviderCompatibilityException("IMAGE_HTTP_ERROR", "PAGE_DOWNLOAD", code)))
        }
        assertFalse(PageDelivery.retryable(ProviderAccessException(429)))
        assertFalse(PageDelivery.retryable(SourceScopeException()))
        assertFalse(PageDelivery.retryable(javax.net.ssl.SSLException("private")))
        assertFalse(PageDelivery.retryable(ProviderCompatibilityException("IMAGE_SIGNATURE_MISMATCH", "PAGE_DOWNLOAD")))
    }
    @Test fun networkDiagnosticsAreSpecificAndSanitized() {
        val failures = listOf(
            java.net.UnknownHostException("private") to "DNS_FAILURE",
            java.net.SocketTimeoutException("private") to "NETWORK_TIMEOUT",
            java.net.ConnectException("private") to "CONNECTION_FAILURE",
            javax.net.ssl.SSLException("private") to "TLS_FAILURE"
        )
        failures.forEach { (exception, expected) ->
            val result = compatibilityFailure(ProbeStage.PAGE_DOWNLOAD, exception)
            assertEquals(expected, result.reason)
            assertEquals("PAGE_DOWNLOAD", result.stage)
            assertFalse(result.message.orEmpty().contains("private"))
        }
    }
    @Test fun verifiedExternalCdnIsImageOnlyAndProviderSpecific() {
        val host = "https://i09.img02.org/image.jpg".toHttpUrl()
        val xcomic = ProviderCdnRegistry.scope("XCOMIC", setOf("xcomic.me"))
        assertTrue(xcomic.permitsImage(host))
        assertFalse(xcomic.permits(host))
        assertFalse(xcomic.permitsImage("https://other.img02.org/image.jpg".toHttpUrl()))
        assertFalse(xcomic.permitsImage("http://i09.img02.org/image.jpg".toHttpUrl()))
        assertFalse(xcomic.permitsImage("https://i09.img02.org:8443/image.jpg".toHttpUrl()))
        assertFalse(xcomic.permitsImage("https://child.i09.img02.org/image.jpg".toHttpUrl()))
        assertFalse(xcomic.permitsImageRedirect("https://xcomic.me/image.jpg".toHttpUrl(), host))
        val ainz = ProviderCdnRegistry.scope("AINZSCANS", setOf("ainzscans.com"))
        assertFalse(ainz.permitsImage(host))
        assertTrue(ainz.permitsImage("https://adminv2.ainzscans01.com/cover.jpg".toHttpUrl()))
        assertFalse(ainz.permitsImage("https://gambar.xyz/page.jpg".toHttpUrl()))
    }
    @Test fun structuredImageDiagnosticsArePreserved() {
        val diagnostic = ProviderCompatibilityException("IMAGE_DECODE", "IMAGE_DECODE",
            imageFormat = "webp", imageBytes = 12345L, sourceWidth = 800, sourceHeight = 3200)
        val classified = compatibilityFailure(ProbeStage.PAGE_DOWNLOAD, diagnostic)
        assertSame(diagnostic, classified)
        assertEquals("webp", classified.imageFormat)
        assertEquals(12345L, classified.imageBytes)
        assertEquals(800, classified.sourceWidth)
        assertEquals(3200, classified.sourceHeight)
    }
    @Test fun scriptResultsAreBounded() {
        assertEquals("hello", LocalScriptRuntime.decodeResult("\"hello\""))
        assertEquals("42", LocalScriptRuntime.decodeResult("42"))
        assertNull(LocalScriptRuntime.decodeResult("null"))
    }
}
