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

    /** Retry a single time for temporary transport/server failures, never for ordinary 4xx errors. */
    fun isRecoverable(error: PlaybackException): Boolean {
        if (isRefreshable(error)) return true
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
