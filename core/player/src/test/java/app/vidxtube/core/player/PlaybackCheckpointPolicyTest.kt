package app.vidxtube.core.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlaybackCheckpointPolicyTest {
    @Test
    fun acceptsCanonicalYouTubeMediaId() {
        assertEquals("dQw4w9WgXcQ", PlaybackCheckpointPolicy.canonicalMediaId("dQw4w9WgXcQ"))
    }

    @Test
    fun trimsCanonicalMediaId() {
        assertEquals("dQw4w9WgXcQ", PlaybackCheckpointPolicy.canonicalMediaId("  dQw4w9WgXcQ  "))
    }

    @Test
    fun rejectsUrlsAndNonCanonicalIds() {
        assertNull(PlaybackCheckpointPolicy.canonicalMediaId("https://youtube.com/watch?v=dQw4w9WgXcQ"))
        assertNull(PlaybackCheckpointPolicy.canonicalMediaId("short"))
        assertNull(PlaybackCheckpointPolicy.canonicalMediaId(null))
    }

    @Test
    fun clampsNegativePositionsToZero() {
        assertEquals(0L, PlaybackCheckpointPolicy.positionMs(-1L))
        assertEquals(42L, PlaybackCheckpointPolicy.positionMs(42L))
    }
}
