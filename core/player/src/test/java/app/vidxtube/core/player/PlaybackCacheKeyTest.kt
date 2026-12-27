package app.vidxtube.core.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class PlaybackCacheKeyTest {
    @Test fun expiringSignaturesDoNotChangeCacheKey() {
        val a = PlaybackCacheKey.fromUri("https://r.googlevideo.com/videoplayback?itag=137&expire=100&sig=alpha")
        val b = PlaybackCacheKey.fromUri("https://r.googlevideo.com/videoplayback?itag=137&expire=200&sig=beta")
        assertEquals(a, b)
    }

    @Test fun differentRepresentationsHaveDifferentKeys() {
        val video = PlaybackCacheKey.fromUri("https://r.googlevideo.com/videoplayback?itag=137&sig=x")
        val audio = PlaybackCacheKey.fromUri("https://r.googlevideo.com/videoplayback?itag=140&sig=x")
        assertNotEquals(video, audio)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsNonHttpUris() { PlaybackCacheKey.fromUri("file:///tmp/media") }
}
