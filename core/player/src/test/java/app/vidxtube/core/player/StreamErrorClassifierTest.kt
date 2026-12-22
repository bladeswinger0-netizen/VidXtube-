package app.vidxtube.core.player

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tests the refresh policy without constructing Android/Media3 framework objects. */
class StreamErrorClassifierTest {
    @Test fun refreshesForbiddenAndGoneResponses() {
        assertTrue(StreamErrorClassifier.isRefreshableStatusCode(403))
        assertTrue(StreamErrorClassifier.isRefreshableStatusCode(410))
    }

    @Test fun doesNotRefreshUnrelatedHttpResponses() {
        assertFalse(StreamErrorClassifier.isRefreshableStatusCode(400))
        assertFalse(StreamErrorClassifier.isRefreshableStatusCode(404))
        assertFalse(StreamErrorClassifier.isRefreshableStatusCode(429))
        assertFalse(StreamErrorClassifier.isRefreshableStatusCode(500))
    }

    @Test fun retriesTemporaryServerAndRateLimitResponses() {\n        assertTrue(StreamErrorClassifier.isTransientStatusCode(408))\n        assertTrue(StreamErrorClassifier.isTransientStatusCode(429))\n        assertTrue(StreamErrorClassifier.isTransientStatusCode(503))\n        assertFalse(StreamErrorClassifier.isTransientStatusCode(404))\n        assertFalse(StreamErrorClassifier.isTransientStatusCode(400))\n    }\n\n    @Test fun doesNotRefreshSuccessfulOrRedirectResponses() {
        assertFalse(StreamErrorClassifier.isRefreshableStatusCode(200))
        assertFalse(StreamErrorClassifier.isRefreshableStatusCode(302))
    }
}
