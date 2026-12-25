package app.vidxtube.core.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlaybackCheckpointPolicyTest {
    @Test fun acceptsOnlyCanonicalYouTubeMediaIds() {
        assertEquals("dQw4w9WgXcQ", PlaybackCheckpointPolicy.canonicalMediaId("dQw4w9WgXcQ"))
        assertNull(PlaybackCheckpointPolicy.canonicalMediaId("https://youtube.com/watch?v=dQw4w9WgXcQ"))
        assertNull(PlaybackCheckpointPolicy.canonicalMediaId("short"))
        assertNull(PlaybackCheckpointPolicy.canonicalMediaId(null))
    }

    @Test fun trimsStableIdAndClampsNegativePosition() {
        assertEquals("dQw4w9WgXcQ", PlaybackCheckpointPolicy.canonicalMediaId(" dQw4w9WgXcQ "))
        assertEquals(0L, PlaybackCheckpointPolicy.positionMs(-42L))
        assertEquals(12_345L, PlaybackCheckpointPolicy.positionMs(12_345L))
    }
}
