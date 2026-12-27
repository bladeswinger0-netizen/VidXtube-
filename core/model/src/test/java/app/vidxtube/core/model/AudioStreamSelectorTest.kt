package app.vidxtube.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AudioStreamSelectorTest {
    private fun stream(url: String, audioOnly: Boolean, bitrate: Long) =
        StreamVariant(url, if (audioOnly) "audio/mp4" else "video/mp4",
            if (audioOnly) null else 720, bitrate, audioOnly)

    @Test
    fun bestIndexSelectsHighestBitrateAudioAndIgnoresVideo() {
        val streams = listOf(
            stream("https://cdn.test/video.mp4", false, 9_000_000L),
            stream("https://cdn.test/audio-low.m4a", true, 96_000L),
            stream("https://cdn.test/audio-high.m4a", true, 256_000L)
        )
        assertEquals(2, AudioStreamSelector.bestIndex(streams))
    }

    @Test
    fun bestIndexRejectsBlankAudioUrls() {
        val streams = listOf(stream("", true, 320_000L), stream("https://cdn.test/video.mp4", false, 5_000_000L))
        assertEquals(-1, AudioStreamSelector.bestIndex(streams))
    }

    @Test
    fun fallbackPrefersNearestLowerAudioBitrate() {
        val streams = listOf(
            stream("https://cdn.test/audio-320.m4a", true, 320_000L),
            stream("https://cdn.test/audio-192.m4a", true, 192_000L),
            stream("https://cdn.test/audio-96.m4a", true, 96_000L),
            stream("https://cdn.test/video.mp4", false, 5_000_000L)
        )
        assertEquals(1, AudioStreamSelector.fallbackIndex(streams, 0))
    }

    @Test
    fun fallbackIsNullForInvalidOrOnlyAudioSelection() {
        val only = listOf(stream("https://cdn.test/audio.m4a", true, 128_000L))
        assertNull(AudioStreamSelector.fallbackIndex(only, 0))
        assertNull(AudioStreamSelector.fallbackIndex(only, 2))
        assertNull(AudioStreamSelector.fallbackIndex(
            listOf(stream("https://cdn.test/video.mp4", false, 5_000_000L)), 0
        ))
    }
    @Test fun remapsPreferredBitrateAfterFreshExtractionReordersFormats() {
        val streams = listOf(
            StreamVariant("high", "audio/mp4", null, 256_000, true),
            StreamVariant("low", "audio/mp4", null, 64_000, true),
            StreamVariant("mid", "audio/mp4", null, 128_000, true)
        )
        assertEquals(2, AudioStreamSelector.selectIndex(streams, 128_000))
        assertEquals(1, AudioStreamSelector.selectIndex(streams, 96_000))
    }
}
