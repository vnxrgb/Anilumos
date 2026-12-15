package com.anilili.data.remote

import java.io.IOException
import java.net.SocketTimeoutException
import javax.net.ssl.SSLException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class HiyoriFallbackTest {
    @Test fun primarySuccessDoesNotCallSecondary() = runBlocking {
        var calls = 0
        val result = withHiyoriFallback(
            primary = { listOf("primary") },
            isEmpty = { it.isEmpty() },
            secondary = { calls++; listOf("secondary") },
        )
        assertEquals(listOf("primary"), result)
        assertEquals(0, calls)
    }

    @Test fun emptyCatalogueCallsSecondaryExactlyOnce() = runBlocking {
        var calls = 0
        val result = withHiyoriFallback(
            primary = { emptyList<String>() },
            isEmpty = { it.isEmpty() },
            secondary = { failure -> assertNull(failure); calls++; listOf("secondary") },
        )
        assertEquals(listOf("secondary"), result)
        assertEquals(1, calls)
    }

    @Test fun temporaryFailureCallsSecondaryExactlyOnce() = runBlocking {
        for (failure in listOf(SocketTimeoutException(), MiruroCatalogApi.ApiRefusal(503, "fixture"))) {
            var calls = 0
            val result = withHiyoriFallback<String>(
                primary = { throw failure },
                secondary = { error -> assertSame(failure, error); calls++; "secondary" },
            )
            assertEquals("secondary", result)
            assertEquals(1, calls)
        }
    }

    @Test fun refusalRateLimitTlsAndCancellationNeverCallSecondary() = runBlocking {
        val failures = listOf(
            MiruroCatalogApi.ApiRefusal(403, "fixture"),
            MiruroCatalogApi.ApiRefusal(429, "fixture"),
            IOException("HTTP 401"), SSLException("fixture"), CancellationException("fixture"),
        )
        for (failure in failures) {
            var calls = 0
            val result = runCatching {
                withHiyoriFallback<String>(
                    primary = { throw failure },
                    secondary = { calls++; "secondary" },
                )
            }
            assertSame(failure, result.exceptionOrNull())
            assertEquals(0, calls)
        }
    }

    @Test fun secondaryFailurePropagatesWithoutRetry() = runBlocking {
        val secondaryFailure = IOException("secondary unavailable")
        var calls = 0
        val result = runCatching {
            withHiyoriFallback<String>(
                primary = { throw SocketTimeoutException() },
                secondary = { calls++; throw secondaryFailure },
            )
        }
        assertSame(secondaryFailure, result.exceptionOrNull())
        assertEquals(1, calls)
    }

    @Test fun missingSecondaryLeavesPrimaryOutcomeUnchanged() = runBlocking {
        assertEquals(emptyList<String>(), withHiyoriFallback(
            primary = { emptyList<String>() }, isEmpty = { it.isEmpty() }, secondary = null,
        ))
        val failure = SocketTimeoutException()
        val result = runCatching {
            withHiyoriFallback<String>(primary = { throw failure }, secondary = null)
        }
        assertSame(failure, result.exceptionOrNull())
    }

    @Test fun emptySecondaryResultDoesNotLoop() = runBlocking {
        var calls = 0
        val result = withHiyoriFallback(
            primary = { emptyList<String>() },
            isEmpty = { it.isEmpty() },
            secondary = { calls++; emptyList<String>() },
        )
        assertTrue(result.isEmpty())
        assertEquals(1, calls)
    }
}
