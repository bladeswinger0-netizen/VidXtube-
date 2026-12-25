package app.vidxtube.core.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Test

class PlaybackDiagnosticsBufferTest {
    @Test fun retainsOnlyTheNewestEventsWithinItsBound() {
        val buffer = PlaybackDiagnosticsBuffer(capacity = 3)
        buffer.record(PlaybackDiagnosticEvent.BUFFERING)
        buffer.record(PlaybackDiagnosticEvent.READY)
        buffer.record(PlaybackDiagnosticEvent.PLAYER_ERROR)
        buffer.record(PlaybackDiagnosticEvent.RECOVERY_REQUESTED)
        assertEquals(listOf(PlaybackDiagnosticEvent.READY, PlaybackDiagnosticEvent.PLAYER_ERROR, PlaybackDiagnosticEvent.RECOVERY_REQUESTED), buffer.snapshot())
    }

    @Test fun snapshotIsAnIndependentCopy() {
        val buffer = PlaybackDiagnosticsBuffer()
        buffer.record(PlaybackDiagnosticEvent.MEDIA_TRANSITION)
        val first = buffer.snapshot()
        buffer.clear()
        assertEquals(listOf(PlaybackDiagnosticEvent.MEDIA_TRANSITION), first)
        assertEquals(emptyList<PlaybackDiagnosticEvent>(), buffer.snapshot())
        assertNotSame(first, buffer.snapshot())
    }

    @Test fun rejectsZeroCapacity() {
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) { PlaybackDiagnosticsBuffer(0) }
    }
}
