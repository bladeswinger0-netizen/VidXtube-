package app.vidxtube.core.network

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsMatchPolicyTest {
    @Test fun acceptsPunctuationAndCaseDifferences() {
        assertTrue(LyricsMatchPolicy.accepts("Don't Start Now", "Dua Lipa", 183_000,
            "don't-start-now", "dua lipa", 184_000))
    }

    @Test fun rejectsDifferentSongWithSameArtist() {
        assertFalse(LyricsMatchPolicy.accepts("Song A", "Artist", 180_000,
            "Song B", "Artist", 180_000))
    }

    @Test fun rejectsSameTitleByDifferentArtist() {
        assertFalse(LyricsMatchPolicy.accepts("Stay", "Artist A", 180_000,
            "Stay", "Artist B", 180_000))
    }

    @Test fun acceptsPrimaryArtistWhenCandidateAddsFeaturedArtist() {
        assertTrue(LyricsMatchPolicy.accepts("Track", "Artist", 180_000,
            "Track", "Artist feat. Guest", 180_000))
    }

    @Test fun rejectsDurationMismatchBeyondTolerance() {
        assertFalse(LyricsMatchPolicy.accepts("Track", "Artist", 180_000,
            "Track", "Artist", 196_000))
    }

    @Test fun toleratesMissingOptionalDurationButNotMissingArtist() {
        assertTrue(LyricsMatchPolicy.accepts("Track", "Artist", 180_000,
            "Track", "Artist", null))
        assertFalse(LyricsMatchPolicy.accepts("Track", "Artist", 180_000,
            "Track", null, 180_000))
    }

    @Test fun acceptsOfficialTopicSuffixNormalization() {
        assertTrue(LyricsMatchPolicy.accepts("Track", "Artist", null,
            "Track", "Artist - Topic", null))
    }

    @Test fun acceptsKnownPromotionalTitleSuffixesWithoutLooseningRecordingIdentity() {
        assertTrue(LyricsMatchPolicy.accepts("Track", "Artist", null,
            "Track - Official Music Video", "Artist", null))
        assertTrue(LyricsMatchPolicy.accepts("Track", "Artist", null,
            "Track [Lyrics]", "Artist", null))
        assertFalse(LyricsMatchPolicy.accepts("Track", "Artist", null,
            "Track (Live)", "Artist", null))
        assertFalse(LyricsMatchPolicy.accepts("Track", "Artist", null,
            "Track (Remix)", "Artist", null))
    }
}
