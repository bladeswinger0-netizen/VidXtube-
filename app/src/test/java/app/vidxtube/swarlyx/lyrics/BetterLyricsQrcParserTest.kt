package app.vidxtube.swarlyx.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BetterLyricsQrcParserTest {
    @Test fun parsesQrcWordTimingAndPreservesHindiSpaces() {
        val qrc = """<QrcInfos><LyricInfo><Lyric_1 LyricContent="[ti:Song]
[ar:Artist]
[1000,1000]धीमे (1000,400)धीमे (1400,400)मन (1800,200)
[2000,800]तेरी (2000,300)आँखों (2300,500)
"/></LyricInfo></QrcInfos>"""
        val result = BetterLyricsAndUnisonClient().parseQrc(qrc, "Song", "Artist")

        assertTrue(result?.isSynced == true)
        assertEquals(2, result?.syncedLines?.size)
        assertEquals("धीमे धीमे मन", result?.syncedLines?.first()?.text)
        assertEquals(listOf("धीमे ", "धीमे ", "मन "), result?.syncedLines?.first()?.words?.map { it.text })
        assertEquals(1_000L, result?.syncedLines?.first()?.words?.first()?.startTimeMs)
        assertEquals(400L, (result?.syncedLines?.first()?.words?.first()?.endTimeMs ?: 0L) - 1_000L)
    }
}
