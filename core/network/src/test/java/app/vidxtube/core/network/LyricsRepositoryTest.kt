package app.vidxtube.core.network

import org.junit.Assert.assertEquals
import org.junit.Test

class LyricsRepositoryTest {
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
}
