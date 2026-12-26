package app.vidxtube.core.player

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tests HTTP retry classification without constructing Android/Media3 framework objects. */
class StreamErrorClassifierTest {
    @Test fun refreshesOnlyExpiredOrForbiddenSignedStreams() {
        assertTrue(StreamErrorClassifier.isRefreshableStatusCode(403))
        assertTrue(StreamErrorClassifier.isRefreshableStatusCode(410))
    }

    @Test fun doesNotTreatOtherResponsesAsExpiredUrls() {
        listOf(200, 301, 302, 400, 401, 404, 408, 425, 429, 500, 503).forEach {
            assertFalse("Unexpected refresh classification for HTTP $it", StreamErrorClassifier.isRefreshableStatusCode(it))
        }
    }

    @Test fun retriesTransientTransportAndServerResponses() {
        listOf(408, 425, 429, 500, 501, 503, 599).forEach {
            assertTrue("Expected HTTP $it to be transient", StreamErrorClassifier.isTransientStatusCode(it))
        }
    }

    @Test fun retriesMediaSourceAndManifestFailuresButNotCancellationOrRendererFaults() {
        listOf(2000, 2001, 2002, 2004, 2010, 3001, 3002, 3003, 3004, 4003, 4004).forEach {
            assertTrue("Expected Media3 error code $it to be recoverable",
                StreamErrorClassifier.isRecoverableErrorCode(it))
        }
        listOf(2009, 4000, 4001, 4002, 4005, 6000).forEach {
            assertFalse("Unexpected Media3 error code $it to be recoverable",
                StreamErrorClassifier.isRecoverableErrorCode(it))
        }
    }

    @Test fun rejectsPermanentClientErrorsAndOutOfRangeStatuses() {
        listOf(200, 301, 302, 400, 401, 403, 404, 410, 499, 600).forEach {
            assertFalse("Unexpected transient classification for HTTP $it", StreamErrorClassifier.isTransientStatusCode(it))
        }
    }
}
