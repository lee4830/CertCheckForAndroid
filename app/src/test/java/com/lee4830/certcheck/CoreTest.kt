package com.lee4830.certcheck

import org.junit.Assert.*
import org.junit.Test

class CoreTest {
    @Test fun normalizesHostAndDefaultsPort() {
        assertEquals(Endpoint("example.com", 443), Endpoint.parse(" EXAMPLE.com. ", ""))
        assertEquals(Endpoint("xn--bcher-kva.de", 8443), Endpoint.parse("bücher.de", "8443"))
        assertEquals(Endpoint("0:0:0:0:0:0:0:1", 443), Endpoint.parse("[::1]", "443"))
    }
    @Test fun rejectsAmbiguousOrInvalidInput() {
        listOf("", "https://example.com/path", "a b.com", "foo/bar", "user@example.com", "-bad.com", "foo:443").forEach { host ->
            assertThrows(IllegalArgumentException::class.java) { Endpoint.parse(host, "443") }
        }
        listOf("0", "65536", "-1", "abc", "443.0").forEach { port ->
            assertThrows(IllegalArgumentException::class.java) { Endpoint.parse("example.com", port) }
        }
    }
    @Test fun expiryUsesExactInstantAndHandlesLessThanOneDay() {
        assertEquals(Expiry.EXPIRED, expiry(1000, 1000).state)
        assertEquals(Expiry.SOON, expiry(1001, 1000).state)
        assertEquals(0L, expiry(1001, 1000).days)
        assertEquals(Expiry.VALID, expiry(1000 + 31L * 86400000, 1000).state)
        assertEquals(Expiry.SOON, expiry(1000 + 30L * 86400000, 1000).state)
    }
    @Test fun wildcardMatchesOneDnsLabelOnly() {
        assertTrue(matchesDns("api.example.com", "*.example.com"))
        assertFalse(matchesDns("example.com", "*.example.com"))
        assertFalse(matchesDns("a.b.example.com", "*.example.com"))
        assertFalse(matchesDns("evil-example.com", "*.example.com"))
        assertFalse(matchesDns("example.com", "*"))
        assertTrue(matchesDns("EXAMPLE.COM", "example.com"))
    }
}
