package app.vidxtube.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class BhavishyaPreferencePolicyTest {
    private val video = BhavishyaDomain.VIDEO
    private val audio = BhavishyaDomain.AUDIO

    @Test fun explicitPositiveFeedbackRaisesMatchingItem() {
        val candidates = listOf(
            BhavishyaCandidate("other", video, "v2", "channel-b"),
            BhavishyaCandidate("liked", video, "v1", "channel-a")
        )
        val signals = listOf(BhavishyaSignal(video, "v1", "channel-a", BhavishyaFeedback.MORE))
        assertEquals(listOf("liked", "other"), BhavishyaPreferencePolicy.rank(candidates, signals, true))
    }

    @Test fun explicitNegativeFeedbackLowersMatchingItem() {
        val candidates = listOf(
            BhavishyaCandidate("disliked", video, "v1", "channel-a"),
            BhavishyaCandidate("neutral", video, "v2", "channel-b")
        )
        val signals = listOf(BhavishyaSignal(video, "v1", "channel-a", BhavishyaFeedback.LESS))
        assertEquals(listOf("neutral", "disliked"), BhavishyaPreferencePolicy.rank(candidates, signals, true))
    }

    @Test fun doesNotMixVideoAndAudio() {
        val candidates = listOf(
            BhavishyaCandidate("video", video, "same-id", "same-creator"),
            BhavishyaCandidate("audio", audio, "audio-id", "same-creator")
        )
        val signals = listOf(BhavishyaSignal(audio, "same-id", "same-creator", BhavishyaFeedback.MORE))
        assertEquals(listOf("audio", "video"), BhavishyaPreferencePolicy.rank(candidates, signals, true))
    }

    @Test fun explicitCreatorPreferenceCanHelpRelatedItems() {
        val candidates = listOf(
            BhavishyaCandidate("other-creator", audio, "a2", "artist-b"),
            BhavishyaCandidate("same-artist", audio, "a1", "artist-a")
        )
        val signals = listOf(BhavishyaSignal(audio, "a0", "artist-a", BhavishyaFeedback.MORE))
        assertEquals(listOf("same-artist", "other-creator"), BhavishyaPreferencePolicy.rank(candidates, signals, true))
    }

    @Test fun disabledModePreservesOriginalOrder() {
        val candidates = listOf(
            BhavishyaCandidate("first", video, "v1", "c1"),
            BhavishyaCandidate("second", video, "v2", "c2")
        )
        val signals = listOf(BhavishyaSignal(video, "v2", "c2", BhavishyaFeedback.MORE))
        assertEquals(listOf("first", "second"), BhavishyaPreferencePolicy.rank(candidates, signals, false))
    }

    @Test fun tiesRemainStable() {
        val candidates = listOf(
            BhavishyaCandidate("first", video, "v1", "c1"),
            BhavishyaCandidate("second", video, "v2", "c2")
        )
        assertEquals(listOf("first", "second"), BhavishyaPreferencePolicy.rank(candidates, emptyList(), true))
    }
}
