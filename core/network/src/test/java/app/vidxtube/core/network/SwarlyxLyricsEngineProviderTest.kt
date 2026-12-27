package app.vidxtube.core.network

import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SwarlyxLyricsEngineProviderTest {
    @Test
    fun parsesPythonLrcResponseAsWordlessSyncedLyrics() {
        val document = SwarlyxLyricsEngineProvider.parseResponse(
            """{"format":"lrc","source":"lrclib","lyrics":"[00:01.00]First line\n[00:03.00]Second line"}""",
            "Track", "Artist", 10_000L, "abcdefghijk"
        )
        assertEquals(true, document?.isSynced)
        assertEquals("Python Lyrics Engine · LRCLIB", document?.provider)
        assertEquals(listOf(1_000L, 3_000L), document?.lines?.map { it.timestampMs })
        assertEquals(emptyList<LyricWord>(), document?.lines?.flatMap { it.words })
    }

    @Test
    fun parsesPlainPythonFallbackWithoutInventingSync() {
        val document = SwarlyxLyricsEngineProvider.parseResponse(
            """{"format":"plain","source":"lrclib","lyrics":"First line\nSecond line"}""",
            "Track", "Artist", null, null
        )
        assertEquals(false, document?.isSynced)
        assertEquals(listOf(null, null), document?.lines?.map { it.timestampMs })
    }

    @Test
    fun parsesBetterLyricsTtmlThroughTheExistingHardenedParser() {
        val ttml = """<tt xmlns="http://www.w3.org/ns/ttml"><body><div><p begin="1s" end="2s"><span begin="1s" end="1.4s">Hello </span><span begin="1.4s" end="2s">world</span></p></div></body></tt>"""
        val payload = buildJsonObject {
            put("format", "ttml")
            put("source", "betterlyrics")
            put("endpoint", "/getLyrics")
            put("lyrics", ttml)
        }.toString()
        val document = SwarlyxLyricsEngineProvider.parseResponse(
            payload, "Track", "Artist", 5_000L, "abcdefghijk"
        )
        assertEquals(true, document?.isSynced)
        assertEquals("Better Lyrics · TTML", document?.provider)
        assertEquals(listOf("Hello ", "world"), document?.lines?.single()?.words?.map { it.text })
    }

    @Test
    fun rejectsUnknownFormatsAndEmptyPayloads() {
        assertNull(SwarlyxLyricsEngineProvider.parseResponse(
            """{"format":"html","source":"unknown","lyrics":"not lyrics"}""",
            "Track", "Artist", 5_000L, null
        ))
        assertNull(SwarlyxLyricsEngineProvider.parseResponse(
            """{"format":"lrc","source":"lrclib","lyrics":""}""",
            "Track", "Artist", 5_000L, null
        ))
    }
}
