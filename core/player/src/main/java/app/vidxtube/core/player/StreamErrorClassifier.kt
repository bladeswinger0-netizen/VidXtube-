package app.vidxtube.core.player

import androidx.media3.common.PlaybackException
import androidx.media3.datasource.HttpDataSource
import java.io.IOException

/** Identifies failures where one bounded fresh extraction can restore playback. */
object StreamErrorClassifier {
    internal fun isRefreshableStatusCode(statusCode: Int): Boolean =
        statusCode == 403 || statusCode == 410

    internal fun isTransientStatusCode(statusCode: Int): Boolean =
        statusCode == 408 || statusCode == 425 || statusCode == 429 ||
            statusCode in 500..599

    fun isRefreshable(error: PlaybackException): Boolean {
        val visited = java.util.Collections.newSetFromMap(
            java.util.IdentityHashMap<Throwable, Boolean>()
        )
        var cause: Throwable? = error
        while (cause != null && visited.add(cause)) {
            if (cause is HttpDataSource.InvalidResponseCodeException) {
                return isRefreshableStatusCode(cause.responseCode)
            }
            cause = cause.cause
        }
        return false
    }

    /**
     * Source/manifest/container failures can be caused by one bad YouTube rendition
     * even when the underlying exception is not an IOException (for example a
     * malformed or unsupported adaptive manifest). The caller's per-item recovery
     * budget keeps these alternate-rendition attempts bounded.
     */
    internal fun isRecoverableErrorCode(errorCode: Int): Boolean =
        (errorCode in 2_000..2_008) ||
            (errorCode in 2_010..2_999) ||
            errorCode in 3_000..3_999 ||
            errorCode == 4_003 || errorCode == 4_004

    /** Retry transient transport and media-source failures; leave DRM/renderer faults alone. */
    fun isRecoverable(error: PlaybackException): Boolean {
        if (isRefreshable(error) || isRecoverableErrorCode(error.errorCode)) return true
        val visited = java.util.Collections.newSetFromMap(
            java.util.IdentityHashMap<Throwable, Boolean>()
        )
        var cause: Throwable? = error
        while (cause != null && visited.add(cause)) {
            if (cause is HttpDataSource.InvalidResponseCodeException) {
                return isTransientStatusCode(cause.responseCode)
            }
            if (cause is IOException) return true
            cause = cause.cause
        }
        return false
    }
}
