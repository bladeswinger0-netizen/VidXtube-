package app.vidxtube.core.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HttpRequestHeaderPolicyTest {
    @Test
    fun addsYouTubeDefaultsWhenProviderDoesNotSupplyHeaders() {
        val headers = HttpRequestHeaderPolicy.withYouTubeDefaults(emptyMap())

        assertEquals(HttpRequestHeaderPolicy.DEFAULT_USER_AGENT, headers["User-Agent"])
        assertEquals("https://www.youtube.com/", headers["Referer"])
        assertEquals("https://www.youtube.com", headers["Origin"])
    }

    @Test
    fun providerHeadersOverrideDefaultsWithoutCaseSensitiveDuplicates() {
        val headers = HttpRequestHeaderPolicy.withYouTubeDefaults(
            mapOf(
                "user-agent" to "provider-agent",
                "referer" to "https://www.youtube.com/watch?v=example",
                "Cookie" to "VISITOR_INFO1_LIVE=test"
            )
        )

        assertEquals("provider-agent", headers["user-agent"])
        assertEquals("https://www.youtube.com/watch?v=example", headers["referer"])
        assertEquals("VISITOR_INFO1_LIVE=test", headers["Cookie"])
        assertTrue(headers.keys.none { it == "User-Agent" })
        assertTrue(headers.keys.none { it == "Referer" })
    }

    @Test
    fun ignoresBlankHeaderNamesAndValues() {
        val headers = HttpRequestHeaderPolicy.withYouTubeDefaults(
            mapOf(" " to "bad", "X-Empty" to " ", "X-Valid" to "yes")
        )

        assertTrue(headers.keys.none { it.isBlank() })
        assertTrue(headers["X-Empty"] == null)
        assertEquals("yes", headers["X-Valid"])
    }
}
