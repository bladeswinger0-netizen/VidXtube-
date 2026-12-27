package app.vidxtube.core.sabr.session

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import app.vidxtube.core.sabr.media.SabrMedia3DataSource
import app.vidxtube.core.sabr.media.SabrSegmentPipe
import kotlinx.coroutines.Deferred
import java.io.Closeable

/**
 * Owns the live bounded pipes and the request job for one selected SABR rendition.
 * Each track pipe has exactly one Media3 consumer. Closing the session cancels both
 * the producer request and every waiting/active track reader.
 */
class SabrStreamingSession internal constructor(
    private val trackPipes: Map<Int, SabrSegmentPipe>,
    private val completion: Deferred<SabrPlaybackSessionCoordinator.InitialResponse>
) : Closeable {

    val selectedItags: Set<Int> get() = trackPipes.keys.toSet()

    fun isActive(): Boolean = completion.isActive

    suspend fun awaitCompletion(): SabrPlaybackSessionCoordinator.InitialResponse =
        completion.await()

    @OptIn(markerClass = [UnstableApi::class])
    fun dataSourceFactory(itag: Int): DataSource.Factory {
        val pipe = trackPipes[itag]
            ?: throw IllegalArgumentException("No SABR pipe exists for selected itag $itag")
        return SabrMedia3DataSource.Factory { pipe }
    }

    fun cancel() {
        trackPipes.values.forEach(SabrSegmentPipe::cancel)
        completion.cancel()
    }

    override fun close() = cancel()
}
