package app.vidxtube.core.extractor

import org.junit.Assert.assertEquals
import org.junit.Test

class CaptionTranscriptRepositoryTest {
    @Test
    fun stripsWebVttHeadersTimingAndMarkup() {
        val raw = """WEBVTT

00:00:00.000 --> 00:00:01.500
<c>Hello &amp; welcome</c>

00:00:01.500 --> 00:00:03.000
to <b>VidxSrot</b>."""
        assertEquals("Hello & welcome\nto VidxSrot.", parseCaptionTranscript(raw, "text/vtt"))
    }

    @Test
    fun removesSrtCueNumbersButKeepsNumericDialogue() {
        val raw = """1
00:00:01,000 --> 00:00:02,000
2026

2
00:00:02,000 --> 00:00:03,000
Done."""
        assertEquals("2026\nDone.", parseCaptionTranscript(raw, "application/x-subrip"))
    }

    @Test
    fun extractsTextFromTtmlParagraphs() {
        val raw = """<?xml version="1.0"?><tt><body><div><p begin="0s" end="1s">First &amp; foremost</p><p begin="1s" end="2s">Second line</p></div></body></tt>"""
        assertEquals("First & foremost\nSecond line", parseCaptionTranscript(raw, "application/ttml+xml"))
    }
}
