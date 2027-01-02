package app.vidxtube.core.network

import org.junit.Assert.assertEquals
import org.junit.Test

class LyricsTimelineTest {
    private val line = LyricLine(
        timestampMs = 1_000L,
        text = "hello world",
        words = listOf(
            LyricWord(1_000L, 1_500L, "hello "),
            LyricWord(1_500L, 2_000L, "world")
        )
    )

    @Test
    fun wordLookupUsesPlaybackPositionByDefault() {
        assertEquals(0, LyricsTimeline.activeWordIndex(line, 1_250L))
        assertEquals(1, LyricsTimeline.activeWordIndex(line, 1_750L))
    }

    @Test
    fun invalidWordTimelineNeverProducesActiveWord() {
        val overlapping = line.copy(words = listOf(
            LyricWord(1_000L, 1_700L, "hello "),
            LyricWord(1_500L, 2_000L, "world")
        ))
        assertEquals(false, LyricsTimeline.hasValidWordTimeline(overlapping))
        assertEquals(-1, LyricsTimeline.activeWordIndex(overlapping, 1_600L))
    }

    @Test
    fun blankAndZeroDurationCuesDisableWordHighlighting() {
        val malformed = line.copy(words = listOf(
            LyricWord(1_000L, 1_000L, "hello "),
            LyricWord(1_500L, 2_000L, "   ")
        ))
        assertEquals(false, LyricsTimeline.hasValidWordTimeline(malformed))
        assertEquals(-1, LyricsTimeline.activeWordIndex(malformed, 1_750L))
    }

    @Test
    fun validOrderedNonOverlappingTimelineRemainsEligible() {
        assertEquals(true, LyricsTimeline.hasValidWordTimeline(line))
        assertEquals(1, LyricsTimeline.activeWordIndex(line, 1_750L))
    }

    @Test
    fun wordLookupAppliesUserSyncOffset() {
        assertEquals(0, LyricsTimeline.activeWordIndex(line, 1_750L, 500L))
        assertEquals(1, LyricsTimeline.activeWordIndex(line, 1_250L, -500L))
    }

    @Test
    fun wordLookupClampsNegativeAdjustedPlayhead() {
        assertEquals(-1, LyricsTimeline.activeWordIndex(line, 100L, 500L))
    }

    @Test
    fun lineLookupAndWordLookupShareOffsetSemantics() {
        assertEquals(-1, LyricsTimeline.activeLineIndex(listOf(line), 1_250L, 500L))
        assertEquals(0, LyricsTimeline.activeLineIndex(listOf(line), 1_250L))
    }
}
