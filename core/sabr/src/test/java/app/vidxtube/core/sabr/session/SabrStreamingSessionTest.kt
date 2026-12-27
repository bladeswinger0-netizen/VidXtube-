package app.vidxtube.core.sabr.session

import app.vidxtube.core.sabr.media.SabrSegmentPipe
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class SabrStreamingSessionTest {
    @Test
    fun cancellationClosesEveryTrackPipeAndCancelsProducer() = runBlocking {
        val audio = SabrSegmentPipe()
        val video = SabrSegmentPipe()
        val completion = CompletableDeferred<SabrPlaybackSessionCoordinator.InitialResponse>()
        val session = SabrStreamingSession(mapOf(140 to audio, 137 to video), completion)

        assertEquals(setOf(140, 137), session.selectedItags)
        assertTrue(session.isActive())
        session.cancel()

        assertTrue(completion.isCancelled)
        assertFalse(session.isActive())
        assertTrue(runCatching { audio.take() }.exceptionOrNull() is IOException)
        assertTrue(runCatching { video.take() }.exceptionOrNull() is IOException)
    }

    @Test
    fun unknownTrackCannotCreateDataSourceFactory() {
        val completion = CompletableDeferred<SabrPlaybackSessionCoordinator.InitialResponse>()
        val session = SabrStreamingSession(mapOf(140 to SabrSegmentPipe()), completion)
        val error = runCatching { session.dataSourceFactory(999) }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
        session.cancel()
    }
}
