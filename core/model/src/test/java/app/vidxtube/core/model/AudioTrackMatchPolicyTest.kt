package app.vidxtube.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioTrackMatchPolicyTest {
    private fun video(
        id: String = "abcdefghijk",
        title: String = "Midnight City",
        artist: String? = "M83",
        duration: Long? = 243L
    ) = Video(id, title, null, artist, null, duration, url = "https://www.youtube.com/watch?v=$id")

    @Test
    fun acceptsExactRecordingAndFiveSecondDurationDifference() {
        val result = AudioTrackMatchPolicy.evaluate(video(), video(title = "Midnight City (Official Audio)", duration = 248L))
        assertTrue(result.accepted)
        assertEquals(5L, result.durationDifferenceSeconds)
    }

    @Test
    fun rejectsDurationDifferenceGreaterThanFiveSeconds() {
        val result = AudioTrackMatchPolicy.evaluate(video(), video(duration = 249L))
        assertFalse(result.accepted)
        assertEquals(6L, result.durationDifferenceSeconds)
    }

    @Test
    fun rejectsDifferentCanonicalRecordingId() {
        val result = AudioTrackMatchPolicy.evaluate(video(), video(id = "zyxwvutsrqp"))
        assertFalse(result.accepted)
    }

    @Test
    fun rejectsTitleMismatch() {
        val result = AudioTrackMatchPolicy.evaluate(video(), video(title = "Different Song"))
        assertFalse(result.accepted)
    }

    @Test
    fun rejectsArtistMismatchButNormalizesTopicChannelSuffix() {
        assertTrue(AudioTrackMatchPolicy.evaluate(
            video(artist = "M83"), video(artist = "M83 - Topic")
        ).accepted)
        assertFalse(AudioTrackMatchPolicy.evaluate(
            video(artist = "M83"), video(artist = "Another Artist")
        ).accepted)
    }

    @Test
    fun toleratesUnavailableOptionalMetadata() {
        assertTrue(AudioTrackMatchPolicy.evaluate(
            video(artist = null, duration = null),
            video(title = "Midnight City", artist = null, duration = null)
        ).accepted)
    }
}
