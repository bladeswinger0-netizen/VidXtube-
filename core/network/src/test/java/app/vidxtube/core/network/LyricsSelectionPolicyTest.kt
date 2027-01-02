package app.vidxtube.core.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class LyricsSelectionPolicyTest {
    private fun document(provider: String, synced: Boolean, wordTimed: Boolean = false) =
        LyricsDocument(
            trackName = "Track",
            artistName = "Artist",
            lines = listOf(
                LyricLine(if (synced) 1_000L else null, "Line",
                    if (wordTimed) listOf(LyricWord(1_000L, 1_500L, "Line")) else emptyList())
            ),
            isSynced = synced,
            provider = provider
        )

    @Test
    fun wordSyncedLyricsBeatLineSyncedAndPlainResults() {
        val plain = document("LRCLIB", false)
        val lineSynced = document("LRCLIB", true)
        val wordSynced = document("LyricsPlus", true, wordTimed = true)
        assertSame(wordSynced, LyricsSelectionPolicy.best(plain, lineSynced, wordSynced))
    }

    @Test
    fun malformedWordCuesDoNotOutrankValidLineSyncedLyrics() {
        val malformed = LyricsDocument(
            trackName = "Track",
            artistName = "Artist",
            lines = listOf(LyricLine(1_000L, "Line", listOf(
                LyricWord(1_000L, 1_000L, "zero length"),
                LyricWord(1_200L, 1_500L, "valid")
            ))),
            isSynced = true,
            provider = "Malformed provider"
        )
        val lineSynced = document("LRCLIB", true)
        assertSame(lineSynced, LyricsSelectionPolicy.best(malformed, lineSynced))
    }

    @Test
    fun overlappingWordCuesDoNotQualifyAsWordSynced() {
        val overlapping = LyricsDocument(
            trackName = "Track",
            artistName = "Artist",
            lines = listOf(LyricLine(1_000L, "Line", listOf(
                LyricWord(1_000L, 1_500L, "first"),
                LyricWord(1_300L, 1_800L, "second")
            ))),
            isSynced = true,
            provider = "Overlapping provider"
        )
        val lineSynced = document("LRCLIB", true)
        assertSame(lineSynced, LyricsSelectionPolicy.best(overlapping, lineSynced))
    }

    @Test
    fun durationConstraintDropsLinesStartingAtOrAfterTrackEnd() {
        val source = LyricsDocument(
            "Track", "Artist",
            listOf(
                LyricLine(1_000L, "Keep"),
                LyricLine(9_999L, "Keep last"),
                LyricLine(10_000L, "Drop at end"),
                LyricLine(12_000L, "Drop after end")
            ),
            isSynced = true
        )
        val bounded = LyricsSelectionPolicy.constrainToDuration(source, 10_000L)
        assertEquals(listOf("Keep", "Keep last"), bounded?.lines?.map { it.text })
    }

    @Test
    fun durationConstraintClipsFinalWordAndDropsWordsStartingAfterEnd() {
        val source = LyricsDocument(
            "Track", "Artist",
            listOf(LyricLine(9_000L, "last words", listOf(
                LyricWord(9_000L, 9_700L, "last"),
                LyricWord(9_700L, 10_500L, "word"),
                LyricWord(10_000L, 10_300L, "outside")
            ))),
            isSynced = true
        )
        val bounded = LyricsSelectionPolicy.constrainToDuration(source, 10_000L)
        assertEquals(
            listOf(LyricWord(9_000L, 9_700L, "last"), LyricWord(9_700L, 10_000L, "word")),
            bounded?.lines?.single()?.words
        )
    }

    @Test
    fun unknownDurationDoesNotChangeProviderTimeline() {
        val source = document("LyricsPlus", true, wordTimed = true)
        assertSame(source, LyricsSelectionPolicy.constrainToDuration(source, null))
    }

    @Test
    fun durationConstraintRemovesEntireMalformedWordTimeline() {
        val malformed = LyricsDocument(
            "Track", "Artist",
            listOf(LyricLine(1_000L, "words", listOf(
                LyricWord(1_000L, 1_600L, "overlap"),
                LyricWord(1_500L, 1_900L, "cue"),
            ))),
            isSynced = true
        )
        val safe = LyricsSelectionPolicy.constrainToDuration(malformed, 5_000L)
        assertEquals(emptyList<LyricWord>(), safe?.lines?.single()?.words)
        assertEquals(false, safe?.let(LyricsSelectionPolicy::hasValidWordTiming))
    }

    @Test
    fun durationConstraintPreservesValidWordTimelineInStartOrder() {
        val source = LyricsDocument(
            "Track", "Artist",
            listOf(LyricLine(1_000L, "words", listOf(
                LyricWord(1_500L, 1_900L, "second"),
                LyricWord(1_000L, 1_400L, "first")
            ))),
            isSynced = true
        )
        val safe = LyricsSelectionPolicy.constrainToDuration(source, 5_000L)
        assertEquals(
            listOf(
                LyricWord(1_000L, 1_400L, "first"),
                LyricWord(1_500L, 1_900L, "second")
            ),
            safe?.lines?.single()?.words
        )
        assertEquals(true, safe?.let(LyricsSelectionPolicy::hasValidWordTiming))
    }

    @Test
    fun durationConstraintRemovesBlankCueAndInvalidatesItsWholeLine() {
        val source = LyricsDocument(
            "Track", "Artist",
            listOf(LyricLine(1_000L, "words", listOf(
                LyricWord(1_000L, 1_400L, "valid"),
                LyricWord(1_500L, 1_900L, "   ")
            ))),
            isSynced = true
        )
        val safe = LyricsSelectionPolicy.constrainToDuration(source, null)
        assertEquals(emptyList<LyricWord>(), safe?.lines?.single()?.words)
    }

    @Test
    fun lineSyncedLyricsBeatPlainResults() {
        val plain = document("LRCLIB", false)
        val synced = document("LyricsPlus", true)
        assertSame(synced, LyricsSelectionPolicy.best(plain, synced))
    }

    @Test
    fun stableSourceOrderBreaksEqualQualityTies() {
        val exact = document("LRCLIB exact", true)
        val search = document("LRCLIB search", true)
        assertSame(exact, LyricsSelectionPolicy.best(exact, search))
    }

    @Test
    fun returnsBestAvailablePlainLyricsWhenNoSyncedSourceExists() {
        val exact = document("LRCLIB exact", false)
        val aggregate = document("LyricsPlus", false)
        assertSame(exact, LyricsSelectionPolicy.best(exact, aggregate))
        assertEquals(false, LyricsSelectionPolicy.best(exact, aggregate)?.isSynced)
    }
}
