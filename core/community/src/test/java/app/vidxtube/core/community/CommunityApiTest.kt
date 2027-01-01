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
    fun deArrowCacheExpiresEntriesAndEvictsLeastRecentlyUsed() {
        val cache = DeArrowBrandingCache(maxEntries = 2, ttlMs = 100L)
        val first = DeArrowBranding("First", null, true)
        val second = DeArrowBranding("Second", null, true)
        val third = DeArrowBranding("Third", null, true)

        cache.put("video01", first, 1_000L)
        cache.put("video02", second, 1_000L)
        assertEquals(first, cache.get("video01", 1_050L))
        cache.put("video03", third, 1_060L)

        assertNull(cache.get("video02", 1_061L))
        assertEquals(first, cache.get("video01", 1_061L))
        assertEquals(third, cache.get("video03", 1_061L))
        assertNull(cache.get("video01", 1_100L))
        assertEquals(1, cache.size())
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
    fun deArrowBrandingParsesAndPreservesCandidatesButOnlyAppliesTrustedEntries() {
        val parsed = parseDeArrowBranding(
            """{"titles":[
                {"title":"Unverified","original":false,"votes":-1,"locked":false,"UUID":"u1"},
                {"title":"A Better Title","original":false,"votes":2,"locked":false,"UUID":"t2"},
                {"title":"Original title","original":true,"votes":4,"locked":true,"UUID":"t3"}
            ],"thumbnails":[
                {"timestamp":18.5,"original":false,"votes":-1,"locked":false,"UUID":"p1"},
                {"timestamp":42.0,"original":false,"votes":3,"locked":false,"UUID":"p2"},
                {"original":true,"votes":2,"locked":true,"UUID":"p3"}
            ]}"""
        )
        assertEquals("A Better Title", parsed.title)
        assertEquals(42.0, parsed.thumbnailTimestampSeconds!!, 0.0)
        assertEquals(3, parsed.titles.size)
        assertEquals(3, parsed.thumbnails.size)
        assertEquals(true, parsed.thumbnails.last().original)
    }

    @Test
    fun deArrowBrandingRejectsInvalidThumbnailTimesAndKeepsOriginalFallback() {
        val parsed = parseDeArrowBranding(
            """{"titles":[],"thumbnails":[
                {"timestamp":-4,"original":false,"votes":3,"locked":false},
                {"timestamp":"NaN","original":false,"votes":2,"locked":false}
            ]}"""
        )
        assertNull(parsed.title)
        assertNull(parsed.thumbnailTimestampSeconds)
        assertEquals(true, parsed.thumbnailIsOriginal)
        assertEquals(0, parsed.thumbnails.size)
    }

    @Test
    fun sponsorVoteUrlEncodesExplicitUpAndDownVotes() {
        val uuid = "a".repeat(64)
        val userId = "123e4567-e89b-12d3-a456-426614174000"
        val up = sponsorVoteUrl(uuid, userId, true)!!
        val down = sponsorVoteUrl(uuid, userId, false)!!
        assertEquals(uuid, up.queryParameter("UUID"))
        assertEquals(userId, up.queryParameter("userID"))
        assertEquals("1", up.queryParameter("type"))
        assertEquals("0", down.queryParameter("type"))
    }

    @Test
    fun sponsorVoteUrlRejectsMalformedSegmentAndLocalIdentity() {
        assertNull(sponsorVoteUrl("not-a-segment", "123e4567-e89b-12d3-a456-426614174000", true))
        assertNull(sponsorVoteUrl("a".repeat(64), "not-a-uuid", false))
    }

    @Test
    fun sponsorCategoriesExposeExpectedSupportedSet() {
        assertEquals(
            setOf("sponsor", "selfpromo", "interaction", "intro", "outro", "preview", "music_offtopic"),
            SponsorCategories.all.toSet()
        )
    }

    @Test
    fun sponsorSubmissionValidationRejectsInvalidRangesAndAcceptsBoundedDrafts() {
        val user = "123e4567-e89b-12d3-a456-426614174000"
        assertEquals(true, isValidSponsorSegmentDraft("abcdefghijk", user, 10.0, 18.0, "sponsor", 120.0))
        assertEquals(false, isValidSponsorSegmentDraft("abcdefghijk", user, -1.0, 18.0, "sponsor", 120.0))
        assertEquals(false, isValidSponsorSegmentDraft("abcdefghijk", user, 18.0, 18.0, "sponsor", 120.0))
        assertEquals(false, isValidSponsorSegmentDraft("abcdefghijk", user, 10.0, 121.0, "sponsor", 120.0))
        assertEquals(false, isValidSponsorSegmentDraft("abcdefghijk", user, 10.0, 18.0, "unknown", 120.0))
    }

    @Test
    fun sponsorCategoryVoteUrlValidatesAndEncodesCategory() {
        val uuid = "a".repeat(64)
        val user = "123e4567-e89b-12d3-a456-426614174000"
        val url = sponsorCategoryVoteUrl(uuid, user, "intro")!!
        assertEquals(uuid, url.queryParameter("UUID"))
        assertEquals(user, url.queryParameter("userID"))
        assertEquals("intro", url.queryParameter("category"))
        assertNull(sponsorCategoryVoteUrl(uuid, user, "invalid"))
        assertNull(sponsorCategoryVoteUrl("bad", user, "intro"))
    }

}
