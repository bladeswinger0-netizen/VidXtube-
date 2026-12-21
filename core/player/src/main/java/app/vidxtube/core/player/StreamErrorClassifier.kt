package app.vidxtube.core.player

import androidx.media3.common.PlaybackException
import androidx.media3.datasource.HttpDataSource

/** Identifies HTTP responses for which a fresh YouTube extraction may repair an expired stream URL. */
object StreamErrorClassifier {
    /** Pure status policy, kept separate so it can be tested without Android framework objects. */
    internal fun isRefreshableStatusCode(statusCode: Int): Boolean =
        statusCode == 403 || statusCode == 410

    fun isRefreshable(error: PlaybackException): Boolean {
        val visited = java.util.Collections.newSetFromMap(
            java.util.IdentityHashMap<Throwable, Boolean>()
        )
        var cause: Throwable? = error
        while (cause != null && visited.add(cause)) {
            if (cause is HttpDataSource.InvalidResponseCodeException &&
                isRefreshableStatusCode(cause.responseCode)
            ) return true
            cause = cause.cause
        }
        return false
    }
}
