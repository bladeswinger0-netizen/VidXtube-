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

    @Test fun boundsWordEndsAndDropsWordsStartingBeyondDurationTolerance() {
        val body = """{"score":0.97,"ttml":"<tt><body><div><p begin='00:05:00.000'><span begin='00:05:00.000' end='00:06:40.000'>tail </span><span begin='00:05:11.000' end='00:05:20.000'>late</span></p></div></body></tt>"}"""
        val result = BetterLyricsProvider.parsePayload(body, "/getLyrics", "Hello", "Adele", 295_000L, "abcdefghijk")
        assertNotNull(result)
        val words = result?.lines?.single()?.words.orEmpty()
        assertEquals(listOf("tail "), words.map { it.text })
        assertEquals(310_000L, words.single().endTimeMs)
    }
}
