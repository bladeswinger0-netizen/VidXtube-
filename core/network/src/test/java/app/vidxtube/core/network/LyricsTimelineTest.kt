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
    fun wordAlignmentPreservesPunctuationSpacingAndCase() {
        val punctuated = LyricLine(
            timestampMs = 0L,
            text = "Hello,   WORLD!",
            words = listOf(
                LyricWord(0L, 400L, "hello"),
                LyricWord(500L, 900L, "world")
            )
        )
        assertEquals(
            listOf(LyricsTimeline.WordTextRange(0, 5), LyricsTimeline.WordTextRange(9, 14)),
            LyricsTimeline.alignWordsToText(punctuated)
        )
    }

    @Test
    fun wordAlignmentAcceptsPunctuationInsideProviderTokens() {
        val punctuated = LyricLine(
            timestampMs = 0L,
            text = "Wait... don't go!",
            words = listOf(
                LyricWord(0L, 300L, "Wait..."),
                LyricWord(400L, 700L, "don't"),
                LyricWord(800L, 1_000L, "go!")
            )
        )
        assertEquals(
            listOf(
                LyricsTimeline.WordTextRange(0, 7),
                LyricsTimeline.WordTextRange(8, 13),
                LyricsTimeline.WordTextRange(14, 17)
            ),
            LyricsTimeline.alignWordsToText(punctuated)
        )
    }

    @Test
    fun wordAlignmentRejectsMissingOrMismatchedTokens() {
        val mismatch = line.copy(
            text = "hello brave world",
            words = listOf(
                LyricWord(1_000L, 1_400L, "hello"),
                LyricWord(1_500L, 2_000L, "world")
            )
        )
        val wrongToken = line.copy(
            words = listOf(
                LyricWord(1_000L, 1_400L, "hello"),
                LyricWord(1_500L, 2_000L, "planet")
            )
        )
        assertEquals(null, LyricsTimeline.alignWordsToText(mismatch))
        assertEquals(null, LyricsTimeline.alignWordsToText(wrongToken))
    }

    @Test
    fun wordAlignmentRejectsOutOfOrderTextTokens() {
        val reversed = line.copy(
            text = "world hello",
            words = listOf(
                LyricWord(1_000L, 1_400L, "hello"),
                LyricWord(1_500L, 2_000L, "world")
            )
        )
        assertEquals(null, LyricsTimeline.alignWordsToText(reversed))
    }

    @Test
    fun wordLookupSaturatesExtremeOffsetArithmetic() {
        assertEquals(-1, LyricsTimeline.activeWordIndex(line, Long.MIN_VALUE, Long.MAX_VALUE))
        assertEquals(1, LyricsTimeline.activeWordIndex(line, Long.MAX_VALUE, Long.MIN_VALUE))
    }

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
