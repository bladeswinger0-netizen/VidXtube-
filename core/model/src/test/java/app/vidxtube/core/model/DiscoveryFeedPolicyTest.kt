package app.vidxtube.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class DiscoveryFeedPolicyTest {
    private fun video(
        id: String,
        channel: String,
        publishedAt: Long?
    ) = Video(
        id = id,
        title = id,
        channelId = channel,
        channelName = channel,
        thumbnailUrl = null,
        durationSeconds = null,
        publishedAtEpochMs = publishedAt,
        url = "https://www.youtube.com/watch?v=$id"
    )

    @Test fun latestSortsNewestFirstAndDeduplicatesByVideoId() {
        val input = listOf(
            video("older-video", "a", 100L),
            video("newest-video", "b", 300L),
            video("middle-video", "a", 200L),
            video("newest-video", "b", 300L)
        )
        assertEquals(
            listOf("newest-video", "middle-video", "older-video"),
            DiscoveryFeedPolicy.order(input, emptySet(), DiscoveryFeedMode.LATEST).map { it.id }
        )
    }

    @Test fun unwatchedModeRemovesItemsAlreadyInLocalHistory() {
        val input = listOf(
            video("watched", "a", 300L),
            video("new", "b", 200L),
            video("also-new", "a", 100L)
        )
        assertEquals(
            listOf("new", "also-new"),
            DiscoveryFeedPolicy.order(input, setOf("watched"), DiscoveryFeedMode.UNWATCHED).map { it.id }
        )
    }

    @Test fun channelMixInterleavesCreatorsWithoutLosingItems() {
        val input = listOf(
            video("a-new", "a", 500L),
            video("a-old", "a", 300L),
            video("b-new", "b", 400L),
            video("b-old", "b", 200L),
            video("c-new", "c", 100L)
        )
        assertEquals(
            listOf("a-new", "b-new", "c-new", "a-old", "b-old"),
            DiscoveryFeedPolicy.order(input, emptySet(), DiscoveryFeedMode.CHANNEL_MIX).map { it.id }
        )
    }

    @Test fun missingDatesRemainAfterDatedItemsInLatestMode() {
        val input = listOf(video("unknown-date", "a", null), video("dated", "b", 1L))
        assertEquals(
            listOf("dated", "unknown-date"),
            DiscoveryFeedPolicy.order(input, emptySet(), DiscoveryFeedMode.LATEST).map { it.id }
        )
    }

    @Test fun blankIdsAreIgnored() {
        val input = listOf(video("", "a", 2L), video("valid", "a", 1L))
        assertEquals(listOf("valid"),
            DiscoveryFeedPolicy.order(input, emptySet(), DiscoveryFeedMode.LATEST).map { it.id })
    }
}
