package app.vidxtube.core.player

import androidx.media3.common.PlaybackException
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.DataSpec
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class StreamErrorClassifierTest {
    @Test fun refreshesForbiddenAndGoneResponses() {
        assertTrue(StreamErrorClassifier.isRefreshable(playbackError(responseCode(403))))
        assertTrue(StreamErrorClassifier.isRefreshable(playbackError(responseCode(410))))
    }

    @Test fun doesNotRefreshUnrelatedHttpResponses() {
        assertFalse(StreamErrorClassifier.isRefreshable(playbackError(responseCode(404))))
        assertFalse(StreamErrorClassifier.isRefreshable(playbackError(responseCode(500))))
    }

    @Test fun doesNotRefreshNonHttpFailures() {
        assertFalse(StreamErrorClassifier.isRefreshable(
            PlaybackException("decoder failure", IllegalStateException("bad codec"), PlaybackException.ERROR_CODE_DECODING_FAILED)
        ))
    }

    private fun playbackError(cause: Throwable) =
        PlaybackException("stream failure", cause, PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS)

    private fun responseCode(code: Int): HttpDataSource.InvalidResponseCodeException =
        HttpDataSource.InvalidResponseCodeException(
            code, "HTTP $code", null, emptyMap(), DataSpec.Builder().setUri("https://youtube.com/watch?v=abcdefghijk").build(), byteArrayOf()
        )
}
