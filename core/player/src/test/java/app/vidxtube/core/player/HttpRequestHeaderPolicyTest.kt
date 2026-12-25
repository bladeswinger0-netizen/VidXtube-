package app.vidxtube.core.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HttpRequestHeaderPolicyTest {
    @Test fun acceptsOrdinaryExtractorHeaders() {
        assertTrue(HttpRequestHeaderPolicy.isSafe("User-Agent", "Mozilla/5.0"))
        assertTrue(HttpRequestHeaderPolicy.isSafe("X-Goog-Visitor-Id", "visitor-token"))
    }

    @Test fun rejectsHeaderInjectionAndInvalidNames() {
        assertFalse(HttpRequestHeaderPolicy.isSafe("X-Test", "safe\\r\\nInjected: yes"))
        assertFalse(HttpRequestHeaderPolicy.isSafe("Bad Header", "value"))
        assertFalse(HttpRequestHeaderPolicy.isSafe("X-Test\\nInjected", "value"))
        assertFalse(HttpRequestHeaderPolicy.isSafe("X-Test", "nul\\u0000value"))
    }

    @Test fun rejectsHopByHopAndFramingHeadersCaseInsensitively() {
        listOf("Host", "CONTENT-LENGTH", "Transfer-Encoding", "Connection", "Proxy-Authorization")
            .forEach { assertFalse("Should reject $it", HttpRequestHeaderPolicy.isSafe(it, "value")) }
    }

    @Test fun filtersUnsafeEntriesWithoutDiscardingSafeHeaders() {
        assertEquals(
            mapOf("Referer" to "https://www.youtube.com/", "Cookie" to "session=abc"),
            HttpRequestHeaderPolicy.filter(
                mapOf(
                    "Referer" to "https://www.youtube.com/",
                    "Cookie" to "session=abc",
                    "Host" to "attacker.example",
                    "X-Test" to "ok\\r\\nInjected: yes"
                )
            )
        )
    }
}
