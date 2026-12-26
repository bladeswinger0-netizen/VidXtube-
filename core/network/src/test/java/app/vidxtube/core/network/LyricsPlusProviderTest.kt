package app.vidxtube.core.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class LyricsPlusProviderTest {
    private val payload = """
        {
          "type":"Word",
          "metadata":{"title":"Hello","artist":"Adele","totalDuration":"295.123","source":"Apple"},
          "lyrics":[
            {"time":1000,"duration":900,"text":"Hello world","syllabus":[
              {"time":1000,"duration":400,"text":"Hello "},
              {"time":1400,"duration":500,"text":"world"}
            ]},
            {"time":2500,"duration":800,"text":"It's me","syllabus":[]}
          ]
        }
    """.trimIndent()

    @Test
    fun parsesLyricsPlusWordTimedTimelineWithoutLosingPrecision() {
        val result = LyricsPlusProvider.parsePayload(payload, "Hello", "Adele", 295_000L)
        assertNotNull(result)
        assertEquals("LyricsPlus", result?.provider)
        assertEquals(true, result?.isSynced)
        assertEquals(1_000L, result?.lines?.first()?.timestampMs)
        assertEquals(listOf(1_000L, 1_400L), result?.lines?.first()?.words?.map { it.startTimeMs })
        assertEquals(1_400L, result?.lines?.first()?.words?.first()?.endTimeMs)
    }

    @Test
    fun rejectsWrongTrackIdentityAndDuration() {
        assertNull(LyricsPlusProvider.parsePayload(payload, "Hello", "Someone Else", 295_000L))
        assertNull(LyricsPlusProvider.parsePayload(payload, "Hello", "Adele", 330_000L))
    }

    @Test
    fun retainsPlainLyricsWithoutPretendingTheyAreSynchronized() {
        val plain = """
            {"type":"None","metadata":{"title":"Hello","artist":"Adele"},
             "lyrics":[{"text":"First line"},{"text":"Second line"}]}
        """.trimIndent()
        val result = LyricsPlusProvider.parsePayload(plain, "Hello", "Adele", null)
        assertNotNull(result)
        assertEquals(false, result?.isSynced)
        assertEquals(listOf(null, null), result?.lines?.map { it.timestampMs })
        assertEquals(emptyList<LyricWord>(), result?.lines?.flatMap { it.words })
    }

    @Test
    fun wordOnlyTimelineIsSortedAndSuppliesItsRealFirstWordAsLineTime() {
        val wordOnly = """
            {"type":"Word","metadata":{"title":"Hello","artist":"Adele"},
             "lyrics":[{"syllabus":[
               {"time":1800,"duration":300,"text":"world"},
               {"time":1000,"duration":800,"text":"Hello "}
             ]}]}
        """.trimIndent()
        val result = LyricsPlusProvider.parsePayload(wordOnly, "Hello", "Adele", null)
        assertNotNull(result)
        assertEquals(true, result?.isSynced)
        assertEquals(1_000L, result?.lines?.single()?.timestampMs)
        assertEquals(listOf(1_000L, 1_800L), result?.lines?.single()?.words?.map { it.startTimeMs })
        assertEquals(1_800L, result?.lines?.single()?.words?.first()?.endTimeMs)
        assertEquals(2_100L, result?.lines?.single()?.words?.last()?.endTimeMs)
    }

    @Test
    fun negativeWordTimestampsAreDiscardedAndCannotCreateSyncedLyrics() {
        val malformed = """
            {"type":"Word","metadata":{"title":"Hello","artist":"Adele"},
             "lyrics":[{"text":"Hello","syllabus":[
               {"time":-100,"duration":500,"text":"bad"}
             ]}]}
        """.trimIndent()
        val result = LyricsPlusProvider.parsePayload(malformed, "Hello", "Adele", null)
        assertNotNull(result)
        assertEquals(false, result?.isSynced)
        assertEquals(emptyList<LyricWord>(), result?.lines?.single()?.words)
        assertEquals(null, result?.lines?.single()?.timestampMs)
    }

    @Test
    fun boundsWordIntervalsAndDropsStartsBeyondRecordingTolerance() {
        val longWords = """
            {"type":"Word","metadata":{"title":"Hello","artist":"Adele","totalDuration":"295.123"},
             "lyrics":[{"time":300000,"text":"tail and late","syllabus":[
               {"time":300000,"duration":100000,"text":"tail "},
               {"time":311000,"duration":5000,"text":"late"}
             ]}]}
        """.trimIndent()
        val result = LyricsPlusProvider.parsePayload(longWords, "Hello", "Adele", 295_000L)
        assertNotNull(result)
        val words = result?.lines?.single()?.words.orEmpty()
        assertEquals(listOf("tail "), words.map { it.text })
        assertEquals(310_000L, words.single().endTimeMs)
        assertEquals(300_000L, result?.lines?.single()?.timestampMs)
    }

    @Test
    fun doesNotCreateFallbackWordIntervalsBeyondDurationTolerance() {
        val boundaryWord = """
            {"type":"Word","metadata":{"title":"Hello","artist":"Adele","totalDuration":"295.123"},
             "lyrics":[{"time":300000,"text":"tail boundary","syllabus":[
               {"time":300000,"duration":100000,"text":"tail "},
               {"time":310000,"text":"boundary"}
             ]}]}
        """.trimIndent()
        val result = LyricsPlusProvider.parsePayload(boundaryWord, "Hello", "Adele", 295_000L)
        assertNotNull(result)
        val words = result?.lines?.single()?.words.orEmpty()
        assertEquals(listOf("tail "), words.map { it.text })
        assertEquals(310_000L, words.single().endTimeMs)
    }

    @Test
    fun cachedLyricsPlusPayloadCanBeRehydrated() {
        val document = LyricsRepository().parseCachedLyrics(
            "Hello", "Adele", LyricsPlusProvider.CACHE_PREFIX + payload, "LyricsPlus", true
        )
        assertEquals(true, document?.isSynced)
        assertEquals(2, document?.lines?.size)
    }
}
