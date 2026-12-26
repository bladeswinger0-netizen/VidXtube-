package app.vidxtube.core.intelligence

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BhavishyaRankingEngineTest {
    @Test fun disabledPersonalisationPreservesSourceRanking() {
        val candidates = listOf(
            BhavishyaCandidate("first", BhavishyaSurface.MUSIC, sourceScore = 0.8),
            BhavishyaCandidate("second", BhavishyaSurface.MUSIC, sourceScore = 0.2)
        )
        val profile = BhavishyaPreferenceProfile(
            personalizationEnabled = false,
            sharedTagAffinity = mapOf("ambient" to 1.0)
        )
        assertEquals(listOf("first", "second"),
            BhavishyaRankingEngine.rank(profile, candidates, BhavishyaSurface.MUSIC).map { it.candidate.id })
    }

    @Test fun sharedTasteSignalsCanServeBothSurfacesWithoutMixingItems() {
        val candidates = listOf(
            BhavishyaCandidate("video-a", BhavishyaSurface.VIDEO, tags = listOf("ambient")),
            BhavishyaCandidate("music-a", BhavishyaSurface.MUSIC, tags = listOf("ambient"))
        )
        val ranked = BhavishyaRankingEngine.rank(
            BhavishyaPreferenceProfile(personalizationEnabled = true, sharedTagAffinity = mapOf("AMBIENT" to 1.0)),
            candidates,
            BhavishyaSurface.MUSIC
        )
        assertEquals(listOf("music-a"), ranked.map { it.candidate.id })
    }

    @Test fun creatorAndArtistAffinitiesRemainSurfaceSpecific() {
        val candidates = listOf(
            BhavishyaCandidate("video", BhavishyaSurface.VIDEO, creatorOrArtistId = "channel-1"),
            BhavishyaCandidate("music", BhavishyaSurface.MUSIC, creatorOrArtistId = "artist-1")
        )
        val profile = BhavishyaPreferenceProfile(
            personalizationEnabled = true,
            videoCreatorAffinity = mapOf("channel-1" to 1.0),
            musicArtistAffinity = mapOf("artist-1" to 0.7)
        )
        assertEquals(1, BhavishyaRankingEngine.rank(profile, candidates, BhavishyaSurface.VIDEO).size)
        assertEquals(1, BhavishyaRankingEngine.rank(profile, candidates, BhavishyaSurface.MUSIC).size)
        assertEquals(0.175, BhavishyaRankingEngine.rank(profile, candidates, BhavishyaSurface.MUSIC).first().score, 0.000001)
    }

    @Test fun recentItemsReceiveAnExplainablePenalty() {
        val candidates = listOf(
            BhavishyaCandidate("recent", BhavishyaSurface.VIDEO, sourceScore = 0.8),
            BhavishyaCandidate("fresh", BhavishyaSurface.VIDEO, sourceScore = 0.7)
        )
        val ranked = BhavishyaRankingEngine.rank(
            BhavishyaPreferenceProfile(personalizationEnabled = true, recentlySeenVideoIds = setOf("RECENT")),
            candidates,
            BhavishyaSurface.VIDEO
        )
        assertEquals("fresh", ranked.first().candidate.id)
        assertTrue(ranked.last().reasons.contains(BhavishyaRankingReason.RECENTLY_SEEN_PENALTY))
    }

    @Test fun avoidedItemsAndCrossSurfaceItemsAreExcluded() {
        val candidates = listOf(
            BhavishyaCandidate("blocked", BhavishyaSurface.MUSIC),
            BhavishyaCandidate("wrong-surface", BhavishyaSurface.VIDEO),
            BhavishyaCandidate("allowed", BhavishyaSurface.MUSIC)
        )
        val ranked = BhavishyaRankingEngine.rank(
            BhavishyaPreferenceProfile(personalizationEnabled = true, avoidedMusicIds = setOf("BLOCKED")),
            candidates,
            BhavishyaSurface.MUSIC
        )
        assertEquals(listOf("allowed"), ranked.map { it.candidate.id })
    }

    @Test fun invalidWeightsAndScoresFailToNeutralBoundedValues() {
        val candidate = BhavishyaCandidate("x", BhavishyaSurface.MUSIC, tags = listOf("genre"), sourceScore = Double.NaN)
        val ranked = BhavishyaRankingEngine.rank(
            BhavishyaPreferenceProfile(
                personalizationEnabled = true,
                sharedTagAffinity = mapOf("genre" to Double.POSITIVE_INFINITY)
            ),
            listOf(candidate),
            BhavishyaSurface.MUSIC
        ).single()
        assertEquals(0.0, ranked.score, 0.0)
        assertFalse(ranked.reasons.contains(BhavishyaRankingReason.SHARED_INTEREST))
    }

    @Test fun equalScoresRetainOriginalOrder() {
        val candidates = listOf(
            BhavishyaCandidate("a", BhavishyaSurface.MUSIC),
            BhavishyaCandidate("b", BhavishyaSurface.MUSIC)
        )
        assertEquals(listOf("a", "b"), BhavishyaRankingEngine.rank(
            BhavishyaPreferenceProfile(personalizationEnabled = true),
            candidates,
            BhavishyaSurface.MUSIC
        ).map { it.candidate.id })
    }
}
