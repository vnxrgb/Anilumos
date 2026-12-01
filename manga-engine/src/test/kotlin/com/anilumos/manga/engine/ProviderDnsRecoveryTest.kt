package com.anilumos.manga.engine

import java.net.InetAddress
import java.net.UnknownHostException
import org.junit.Assert.*
import org.junit.Test

class ProviderDnsRecoveryTest {
    @Test fun transientLookupRecoversOnSameResolver() {
        var calls = 0
        val expected = InetAddress.getByAddress(byteArrayOf(8, 8, 8, 8))
        val addresses = resolveProviderAddresses("example.org") {
            assertEquals("example.org", it)
            if (++calls == 1) throw UnknownHostException("fixture")
            listOf(expected)
        }
        assertEquals(listOf(expected), addresses)
        assertEquals(2, calls)
    }
    @Test fun persistentFailureStopsAfterTwoAttempts() {
        var calls = 0
        val error = assertThrows(ProviderDnsException::class.java) {
            resolveProviderAddresses("example.org") { calls++; throw UnknownHostException("fixture") }
        }
        assertEquals(2, calls)
        assertFalse(error.blockedAddress)
        assertEquals("example.org", compatibilityFailure(ProbeStage.SELECT_TITLE, error).candidateHost)
    }
    @Test fun privateAddressIsNotRetriedOrAccepted() {
        var calls = 0
        val error = assertThrows(ProviderDnsException::class.java) {
            resolveProviderAddresses("example.org") {
                calls++
                listOf(InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1)))
            }
        }
        assertEquals(1, calls)
        assertTrue(error.blockedAddress)
        assertEquals("NON_PUBLIC_DNS", compatibilityFailure(ProbeStage.SELECT_TITLE, error).reason)
    }
}
