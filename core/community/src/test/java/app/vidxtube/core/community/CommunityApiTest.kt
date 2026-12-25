package app.vidxtube.core.community

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CommunityApiTest {
    @Test
    fun sponsorResponseFiltersOtherVideosAndNonSkipActions() {
        val payload = """
            [
              {"videoID":"wanted1","segments":[
                {"segment":[12.0,18.0],"category":"sponsor","actionType":"skip","UUID":"a"},
                {"segment":[20.0,25.0],"category":"intro","actionType":"mute"}
              ]},
              {"videoID":"other1","segments":[
                {"segment":[1.0,9.0],"category":"sponsor","actionType":"skip","UUID":"wrong-video"}
              ]}
            ]
        """.trimIndent()

        val result = parseSponsorSegments(payload, "wanted1")

        assertEquals(1, result.size)
        assertEquals(12.0, result.single().startSeconds, 0.0)
        assertEquals(18.0, result.single().endSeconds, 0.0)
        assertEquals("a", result.single().uuid)
    }

    @Test
    fun sponsorResponseRejectsInvalidRangesAndSortsValidSegments() {
        val payload = """
            [{"videoID":"wanted1","segments":[
              {"segment":[8.0,4.0],"category":"sponsor","actionType":"skip"},
              {"segment":[-1.0,2.0],"category":"sponsor","actionType":"skip"},
              {"segment":[30.0,35.0],"category":"outro","actionType":"skip"},
              {"segment":[10.0,15.0],"category":"intro","actionType":"skip"}
            ]}]
        """.trimIndent()

        val result = parseSponsorSegments(payload, "wanted1")

        assertEquals(listOf(10.0, 30.0), result.map { it.startSeconds })
    }

    @Test
    fun sponsorResponseSkipsMalformedRecordsAndRequiresExplicitSkipAction() {
        val payload = """
            [
              {"videoID":"wanted1","segments":[
                {"segment":[1.0,4.0],"category":"sponsor"},
                {"segment":[{"bad":true},8.0],"category":"sponsor","actionType":"skip"},
                {"segment":[5.0,9.0],"category":"sponsor","actionType":"skip"}
              ]},
              {"videoID":{"unexpected":"object"},"segments":[]}
            ]
        """.trimIndent()

        val result = parseSponsorSegments(payload, "wanted1")

        assertEquals(1, result.size)
        assertEquals(5.0, result.single().startSeconds, 0.0)
    }

    @Test
    fun deArrowRemovesFormattingMarkerAndRejectsBlankTitle() {
        assertEquals("A Better Title", cleanDeArrowTitle(">A Better Title"))
        assertNull(cleanDeArrowTitle("   "))
    }
    @Test
    fun returnDislikeStatsComputesLikeRatioWithoutLosingRawCounts() {
        val stats = ReturnDislikeStats(likes = 75, dislikes = 25, rating = 3.0)
        assertEquals(75.0, stats.likeRatioPercent!!, 0.001)
        assertEquals(75L, stats.likes)
        assertEquals(25L, stats.dislikes)
    }

    @Test
    fun deArrowThumbnailUrlUsesVideoAndTimestampAndRejectsInvalidInput() {
        val api = CommunityApi()
        val url = api.deArrowThumbnailUrl("abcdefghijk", 42.5)
        assertEquals(
            "https://dearrow-thumb.ajay.app/api/v1/getThumbnail?videoID=abcdefghijk&time=42.5",
            url
        )
        assertNull(api.deArrowThumbnailUrl("bad", 42.5))
        assertNull(api.deArrowThumbnailUrl("abcdefghijk", Double.NaN))
    }

    @Test
    fun sponsorCategoriesExposeExpectedSupportedSet() {
        assertEquals(
            setOf("sponsor", "selfpromo", "interaction", "intro", "outro", "preview", "music_offtopic"),
            SponsorCategories.all.toSet()
        )
    }

}
