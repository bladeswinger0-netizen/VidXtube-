package app.vidxtube.core.player

import androidx.media3.common.PlaybackException
import androidx.media3.datasource.HttpDataSource

/** Identifies HTTP responses for which a fresh YouTube extraction may repair an expired stream URL. */
object StreamErrorClassifier {
    private val refreshableStatusCodes = setOf(403, 410)

    fun isRefreshable(error: PlaybackException): Boolean {
        val visited = java.util.Collections.newSetFromMap(
            java.util.IdentityHashMap<Throwable, Boolean>()
        )
        var cause: Throwable? = error
        while (cause != null && visited.add(cause)) {
            if (cause is HttpDataSource.InvalidResponseCodeException &&
                cause.responseCode in refreshableStatusCodes
            ) return true
            cause = cause.cause
        }
        return false
    }
}
