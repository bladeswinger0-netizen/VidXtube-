package app.vidxtube.core.network

import org.junit.Assert.assertEquals
import org.junit.Test

class LyricsRepositoryTest {
    @Test
    fun cachedEnhancedLyricsRestoreRealWordTimestamps() {
        val document = LyricsRepository().parseCachedLyrics(
            "Track", "Artist",
            "[00:10.00]<00:10.00>Hello <00:10.45>world",
            "LRCLIB", true
        )
        assertEquals(true, document?.isSynced)
        assertEquals(listOf(10_000L, 10_450L), document?.lines?.single()?.words?.map { it.startTimeMs })
    }

    @Test
    fun cachedPlainLyricsRemainUntimed() {
        val document = LyricsRepository().parseCachedLyrics(
            "Track", "Artist", "First line\nSecond line", "Lyrics.ovh", false
        )
        assertEquals(false, document?.isSynced)
        assertEquals(listOf(null, null), document?.lines?.map { it.timestampMs })
        assertEquals(emptyList<LyricWord>(), document?.lines?.flatMap { it.words })
    }

    @Test
    fun parsesEnhancedLrcWordTimestampsAndBuildsReadableLine() {
        val line = LyricsRepository.parseLrcLines(
            "[00:10.00]<00:10.00>Hello <00:10.45>beautiful <00:11.10>world"
        ).single()

        assertEquals(10_000L, line.timestampMs)
        assertEquals("Hello beautiful world", line.text)
        assertEquals(listOf("Hello ", "beautiful ", "world"), line.words.map { it.text })
        assertEquals(listOf(10_000L, 10_450L, 11_100L), line.words.map { it.startTimeMs })
        assertEquals(11_600L, line.words.last().endTimeMs)
    }

    @Test
    fun highlightsTheWordUnderTheLivePlayhead() {
        val line = LyricsRepository.parseLrcLines(
            "[00:10.00]<00:10.00>Hello <00:10.45>beautiful <00:11.10>world"
        ).single()

        assertEquals(0, LyricsTimeline.activeWordIndex(line, 10_200L))
        assertEquals(1, LyricsTimeline.activeWordIndex(line, 10_700L))
        assertEquals(2, LyricsTimeline.activeWordIndex(line, 11_300L))
        assertEquals(-1, LyricsTimeline.activeWordIndex(line, 9_999L))
    }

    @Test
    fun keepsOrdinaryLrcLinesWithoutFabricatingWordTiming() {
        val line = LyricsRepository.parseLrcLines("[00:10.00]Ordinary lyric").single()
        assertEquals("Ordinary lyric", line.text)
        assertEquals(emptyList<LyricWord>(), line.words)
    }

    @Test
    fun parsesPlainLyricsWithoutInventingTimestamps() {
        val lines = LyricsRepository.parsePlainLines("First line\n\nSecond line")

        assertEquals(listOf("First line", "Second line"), lines.map { it.text })
        assertEquals(listOf(null, null), lines.map { it.timestampMs })
        assertEquals(false, lines.any { it.words.isNotEmpty() })
    }

    @Test
    fun parsesAndSortsSyncedLyrics() {
        val lines = LyricsRepository.parseLrcLines(
            "[00:02.50]Second line\n[00:01.20]First line"
        )

        assertEquals(2, lines.size)
        assertEquals(1_200L, lines[0].timestampMs)
        assertEquals("First line", lines[0].text)
        assertEquals(2_500L, lines[1].timestampMs)
        assertEquals("Second line", lines[1].text)
    }

    @Test
    fun expandsMultipleTimestampsOnOneLine() {
        val lines = LyricsRepository.parseLrcLines("[00:01.2][00:02.34]Repeated lyric")

        assertEquals(listOf(1_200L, 2_340L), lines.map { it.timestampMs })
        assertEquals(listOf("Repeated lyric", "Repeated lyric"), lines.map { it.text })
    }

    @Test
    fun treatsOutOfRangeSecondsAsUntimedInsteadOfInventingAPlaybackPosition() {
        val lines = LyricsRepository.parseLrcLines("[00:99.00]Malformed timestamp")
        assertEquals(1, lines.size)
        assertEquals(null, lines.single().timestampMs)
        assertEquals("Malformed timestamp", lines.single().text)
    }

    @Test
    fun preservesMillisecondPrecisionForThreeDigitFractions() {
        val lines = LyricsRepository.parseLrcLines("[01:02.345]Precise line")
        assertEquals(62_345L, lines.single().timestampMs)
    }

    @Test
    fun preservesUntimedLinesWithoutInventingTimestamps() {
        val lines = LyricsRepository.parseLrcLines("[00:01.00]Timed\nUn-timed")

        assertEquals(2, lines.size)
        assertEquals(null, lines[1].timestampMs)
        assertEquals("Un-timed", lines[1].text)
    }
    @Test
    fun highlightsTheLastTimestampAtOrBeforeTheCurrentPlayhead() {
        val lines = LyricsRepository.parseLrcLines(
            "[00:01.00]First\n[00:03.00]Second\n[00:05.00]Third"
        )
        assertEquals(0, LyricsTimeline.activeLineIndex(lines, 1_000L))
        assertEquals(1, LyricsTimeline.activeLineIndex(lines, 4_999L))
        assertEquals(2, LyricsTimeline.activeLineIndex(lines, 5_000L))
    }

    @Test
    fun doesNotHighlightLyricsBeforeTheFirstTimedLine() {
        val lines = LyricsRepository.parseLrcLines("[00:04.00]First")
        assertEquals(-1, LyricsTimeline.activeLineIndex(lines, 3_999L))
    }

    @Test
    fun skipsUntimedLinesWhenFindingTheActiveSyncedLine() {
        val lines = listOf(
            LyricLine(1_000L, "First"),
            LyricLine(null, "Section title"),
            LyricLine(4_000L, "Second")
        )
        assertEquals(0, LyricsTimeline.activeLineIndex(lines, 2_000L))
        assertEquals(2, LyricsTimeline.activeLineIndex(lines, 4_000L))
    }

    @Test
    fun manualSyncOffsetMovesTheHighlightedWordOnTheSamePlayhead() {
        val line = LyricsRepository.parseLrcLines(
            "[00:10.00]<00:10.00>Hello <00:10.50>world"
        ).single()
        assertEquals(0, LyricsTimeline.activeWordIndex(line, 10_700L, offsetMs = 300L))
        assertEquals(1, LyricsTimeline.activeWordIndex(line, 10_700L, offsetMs = 100L))
        assertEquals(-1, LyricsTimeline.activeWordIndex(line, 10_700L, offsetMs = 800L))
    }

    @Test
    fun manualSyncOffsetMovesTheHighlightedLineWithoutChangingLyrics() {
        val lines = LyricsRepository.parseLrcLines(
            "[00:01.00]First\n[00:03.00]Second"
        )
        assertEquals(1, LyricsTimeline.activeLineIndex(lines, 3_000L))
        assertEquals(0, LyricsTimeline.activeLineIndex(lines, 3_000L, offsetMs = 2_000L))
        assertEquals(1, LyricsTimeline.activeLineIndex(lines, 1_000L, offsetMs = -2_000L))
    }

    @Test
    fun handlesUnsortedInputAndNegativePlayheadsSafely() {
        val lines = listOf(
            LyricLine(5_000L, "Later"),
            LyricLine(2_000L, "Earlier"),
            LyricLine(null, "Untimed")
        )
        assertEquals(-1, LyricsTimeline.activeLineIndex(lines, -1L))
        assertEquals(1, LyricsTimeline.activeLineIndex(lines, 3_000L))
        assertEquals(0, LyricsTimeline.activeLineIndex(lines, 6_000L))
    }

    @Test
    fun sortsOutOfOrderWordTimestampsAndKeepsEveryWordIntervalPositive() {
        val line = LyricsRepository.parseLrcLines(
            "[00:10.00]<00:11.00>second <00:10.00>first"
        ).single()

        assertEquals(listOf("first", "second "), line.words.map { it.text })
        assertEquals(listOf(10_000L, 11_000L), line.words.map { it.startTimeMs })
        assertEquals(true, line.words.all { it.endTimeMs > it.startTimeMs })
    }

    @Test
    fun cachedWordTimedLyricsRemainSyncedWhenLineTimestampIsMalformed() {
        val document = LyricsRepository().parseCachedLyrics(
            "Track", "Artist", "[00:99.00]<00:10.00>Hello", "LRCLIB", true
        )

        assertEquals(true, document?.isSynced)
        assertEquals(null, document?.lines?.single()?.timestampMs)
        assertEquals(10_000L, document?.lines?.single()?.words?.single()?.startTimeMs)
    }


    @Test
    fun seekingForwardAndBackwardRecomputesLineAndWordHighlightsFromThePlayhead() {
        val lines = LyricsRepository.parseLrcLines(
            "[00:01.00]<00:01.00>First <00:01.50>line\\n" +
                "[00:03.00]<00:03.00>Second <00:03.50>line"
        )

        // A seek is a discontinuous playhead update, not an incremental lyric step.
        assertEquals(0, LyricsTimeline.activeLineIndex(lines, 1_700L))
        assertEquals(1, LyricsTimeline.activeWordIndex(lines[0], 1_700L))
        assertEquals(1, LyricsTimeline.activeLineIndex(lines, 3_700L))
        assertEquals(1, LyricsTimeline.activeWordIndex(lines[1], 3_700L))
        assertEquals(0, LyricsTimeline.activeLineIndex(lines, 1_200L))
        assertEquals(0, LyricsTimeline.activeWordIndex(lines[0], 1_200L))
        assertEquals(-1, LyricsTimeline.activeLineIndex(lines, 500L))
        assertEquals(-1, LyricsTimeline.activeWordIndex(lines[0], 500L))
    }

}
