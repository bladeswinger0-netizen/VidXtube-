package app.vidxtube.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioStreamHealthPolicyTest {
    private fun audio(url: String, mime: String? = "audio/mp4", bitrate: Long? = 128_000L) =
        StreamVariant(url, mime, null, bitrate, true)

    @Test fun acceptsHttpsAudioRendition() {
        assertTrue(AudioStreamHealthPolicy.isPlayableAudio(audio("https://rr.googlevideo.com/audio.m4a")))
    }

    @Test fun rejectsHttpAndMalformedUrls() {
        assertFalse(AudioStreamHealthPolicy.isPlayableAudio(audio("http://cdn.test/audio.m4a")))
        assertFalse(AudioStreamHealthPolicy.isPlayableAudio(audio("not a url")))
    }

    @Test fun rejectsVideoMimeAndMergedAudioVariants() {
        assertFalse(AudioStreamHealthPolicy.isPlayableAudio(audio("https://cdn.test/video.mp4", "video/mp4")))
        assertFalse(AudioStreamHealthPolicy.isPlayableAudio(
            audio("https://cdn.test/audio.m4a").copy(audioUrl = "https://cdn.test/second.m4a")
        ))
    }

    @Test fun toleratesMissingMimeAndBitrateButRejectsDuplicateUrls() {
        val stream = audio("https://cdn.test/audio", mime = null, bitrate = null)
        assertTrue(AudioStreamHealthPolicy.isPlayableAudio(stream))
        assertEquals(1, AudioStreamHealthPolicy.filterPlayableAudio(listOf(stream, stream)).size)
    }

    @Test fun rejectsCredentialsAndLocalhost() {
        assertFalse(AudioStreamHealthPolicy.isPlayableAudio(audio("https://user:pass@cdn.test/audio.m4a")))
        assertFalse(AudioStreamHealthPolicy.isPlayableAudio(audio("https://localhost/audio.m4a")))
        assertFalse(AudioStreamHealthPolicy.isPlayableAudio(audio("https://media.local/audio.m4a")))
        assertFalse(AudioStreamHealthPolicy.isPlayableAudio(audio("https://host.localhost/audio.m4a")))
    }
}
