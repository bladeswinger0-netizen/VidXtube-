package app.vidxtube.core.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class BetterLyricsProviderTest {
    private val ttml = """
        {"score":0.97,"ttml":"<tt xmlns=\"http://www.w3.org/ns/ttml\"><body><div><p begin=\"00:00:10.000\" end=\"00:00:11.000\"><span begin=\"00:00:10.000\" end=\"00:00:10.400\">Hello </span><span begin=\"00:00:10.400\" end=\"00:00:11.000\">world</span></p></div></body></tt>"}
    """.trimIndent()

    @Test fun parsesSyllableTimedTtmlAndPreservesSpanWhitespace() {
        val result = BetterLyricsProvider.parsePayload(ttml, "/getLyrics", "Hello", "Adele", 295_000L, "abcdefghijk")
        assertNotNull(result)
        assertEquals("Better Lyrics · TTML", result?.provider)
        assertEquals("Hello world", result?.lines?.single()?.text)
        assertEquals(listOf("Hello ", "world"), result?.lines?.single()?.words?.map { it.text })
        assertEquals(listOf(10_000L, 10_400L), result?.lines?.single()?.words?.map { it.startTimeMs })
    }

    @Test fun parsesNestedFormattingSpansWithoutDuplicatingWords() {
        val nested = """{"score":0.99,"ttml":"<tt xmlns=\"http://www.w3.org/ns/ttml\"><body><div><p begin=\"00:00:10.000\" end=\"00:00:12.000\"><span begin=\"00:00:10.000\" end=\"00:00:10.700\"><span>Good </span><span>morning </span></span><span begin=\"00:00:10.700\" end=\"00:00:12.000\"><span>everyone</span></span></p></div></body></tt>"}"""
        val result = BetterLyricsProvider.parsePayload(nested, "/getLyrics", "Good morning", "Artist", 180_000L, "abcdefghijk")
        assertNotNull(result)
        assertEquals("Good morning everyone", result?.lines?.single()?.text)
        assertEquals(listOf("Good morning ", "everyone"), result?.lines?.single()?.words?.map { it.text })
        assertEquals(listOf(10_000L, 10_700L), result?.lines?.single()?.words?.map { it.startTimeMs })
    }

    @Test fun rejectsLowConfidenceTtmlMatches() {
        assertNull(BetterLyricsProvider.parsePayload(ttml.replace("0.97", "0.42"),
            "/getLyrics", "Hello", "Adele", 295_000L, "abcdefghijk"))
    }

    @Test fun parsesQrcWordDurationsAndDropsCreditsAndMetadata() {
        val qrc = """{"lyrics":"<QrcInfos><LyricInfo><Lyric_1 LyricContent='[ti:Hello]&#10;[ar:Adele]&#10;[10000,900]Hello (10000,400)world(10400,500)&#10;[11000,1000]Lyrics by：(11000,300)Writer(11300,700)'/></LyricInfo></QrcInfos>","provider":"qq"}"""
        val result = BetterLyricsProvider.parsePayload(qrc, "/qq/getLyrics", "Hello", "Adele", 295_000L, "abcdefghijk")
        assertNotNull(result)
        assertEquals("Hello world", result?.lines?.single()?.text)
        assertEquals(listOf(10_000L, 10_400L), result?.lines?.single()?.words?.map { it.startTimeMs })
        assertEquals(listOf(10_400L, 10_900L), result?.lines?.single()?.words?.map { it.endTimeMs })
    }

    @Test fun rejectsQrcWordCuesOutsideTheirLineWindow() {
        val qrc = """{"lyrics":"<QrcInfos><LyricInfo><Lyric_1 LyricContent='[10000,1000]Hello (9000,300)world(10500,800)&#10;[12000,1000]Again (12000,400)'/></LyricInfo></QrcInfos>"}"""
        val result = BetterLyricsProvider.parsePayload(qrc, "/qq/getLyrics", "Song", "Artist", 180_000L, "abcdefghijk")
        assertNotNull(result)
        val first = result!!.lines.first()
        assertEquals(listOf("world"), first.words.map { it.text })
        assertEquals(listOf(10_500L), first.words.map { it.startTimeMs })
        assertEquals(listOf(11_000L), first.words.map { it.endTimeMs })
    }

    @Test fun clipsQrcWordEndToLineDuration() {
        val qrc = """{"lyrics":"<QrcInfos><LyricInfo><Lyric_1 LyricContent='[10000,1000]Hello (10000,2500)'/></LyricInfo></QrcInfos>"}"""
        val result = BetterLyricsProvider.parsePayload(qrc, "/qq/getLyrics", "Song", "Artist", 180_000L, "abcdefghijk")
        assertEquals(11_000L, result?.lines?.single()?.words?.single()?.endTimeMs)
    }

    @Test fun parsesKugouLrcFallbackWithoutInventingWordTiming() {
        val body = """{"lyrics":"[00:10.00]Hello\n[00:12.00]world","provider":"kugou"}"""
        val result = BetterLyricsProvider.parsePayload(body, "/kugou/getLyrics", "Hello", "Adele", 295_000L, "abcdefghijk")
        assertNotNull(result)
        assertEquals(2, result?.lines?.size)
        assertEquals(false, result?.lines?.any { it.words.isNotEmpty() })
        assertEquals(listOf(10_000L, 12_000L), result?.lines?.map { it.timestampMs })
    }

    @Test fun rejectsLyricsOutsideRequestedRecordingDuration() {
        val tooLong = ttml.replace("00:00:10.000", "00:06:00.000")
            .replace("00:00:10.400", "00:06:00.400").replace("00:00:11.000", "00:06:01.000")
        assertNull(BetterLyricsProvider.parsePayload(tooLong, "/getLyrics", "Hello", "Adele", 295_000L, "abcdefghijk"))
    }
    @Test fun parsesTtmlSeparatorsBetweenTimedSpans() {
        val body = """{"score":0.99,"ttml":"<tt xmlns=\"http://www.w3.org/ns/ttml\"><body><div><p begin=\"00:00:10.000\"><span begin=\"00:00:10.000\" end=\"00:00:10.400\">They</span> <span begin=\"00:00:10.400\" end=\"00:00:10.800\">say,</span> <span begin=\"00:00:10.800\" end=\"00:00:11.200\">hello</span></p></div></body></tt>"}"""
        val result = BetterLyricsProvider.parsePayload(body, "/getLyrics", "Song", "Artist", 180_000L, "abcdefghijk")
        assertEquals("They say, hello", result?.lines?.single()?.text)
        assertEquals(listOf("They", " say,", " hello"), result?.lines?.single()?.words?.map { it.text })
    }

    @Test fun parsesWordTimedLrcWithoutLineTimestamp() {
        val lines = LyricsRepository.parseLrcLines("<00:10.00>They <00:10.40>say, <00:10.80>hello")
        assertEquals(1, lines.size)
        assertEquals("They say, hello", lines.single().text)
        assertEquals(10_000L, lines.single().timestampMs)
        assertEquals(listOf("They ", "say, ", "hello"), lines.single().words.map { it.text })
    }

    @Test fun dropsOverlappingAndOutOfDurationWordCues() {
        val payload = """{"score":0.99,"ttml":"<tt xmlns=\"http://www.w3.org/ns/ttml\"><body><div><p begin=\"00:00:10.000\" end=\"00:00:12.000\"><span begin=\"00:00:10.000\" end=\"00:00:10.800\">First </span><span begin=\"00:00:10.500\" end=\"00:00:11.000\">overlap </span><span begin=\"00:00:11.000\" end=\"00:00:12.000\">last</span></p></div></body></tt>"}"""
        val result = BetterLyricsProvider.parsePayload(payload, "/getLyrics", "Song", "Artist", 10_900L, "abcdefghijk")
        assertNotNull(result)
        assertEquals(listOf("First ", "last"), result?.lines?.single()?.words?.map { it.text })
        assertEquals(listOf(10_000L, 11_000L), result?.lines?.single()?.words?.map { it.startTimeMs })
    }

    @Test fun rejectsZeroLengthWordCueInsteadOfCreatingKaraokeTiming() {
        val payload = """{"score":0.99,"ttml":"<tt xmlns=\"http://www.w3.org/ns/ttml\"><body><div><p begin=\"00:00:10.000\"><span begin=\"00:00:10.000\">untimed</span></p></div></body></tt>"}"""
        val result = BetterLyricsProvider.parsePayload(payload, "/getLyrics", "Song", "Artist", 180_000L, "abcdefghijk")
        assertNotNull(result)
        assertEquals(emptyList<LyricWord>(), result?.lines?.single()?.words)
        assertEquals("untimed", result?.lines?.single()?.text)
    }

}
