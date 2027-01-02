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
