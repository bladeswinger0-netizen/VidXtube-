package app.vidxtube.core.extractor

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class YouTubeAccessFailurePolicyTest {
    @Test fun detectsYoutubeAnonymousAccessChallenges() {
        assertTrue(YouTubeAccessFailurePolicy.isAuthenticationGate(
            "ERROR: [youtube] LOGIN_REQUIRED: Sign in to confirm that you're not a bot"
        ))
        assertTrue(YouTubeAccessFailurePolicy.isAuthenticationGate("Sign in to confirm you're not a bot"))
    }

    @Test fun doesNotMisclassifyOrdinaryFailures() {
        listOf("connection reset", "HTTP Error 503", "video unavailable", "private video").forEach {
            assertFalse(it, YouTubeAccessFailurePolicy.isAuthenticationGate(it))
        }
    }
}
