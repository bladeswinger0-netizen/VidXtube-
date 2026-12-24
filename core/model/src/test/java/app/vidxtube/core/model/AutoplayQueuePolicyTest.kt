package app.vidxtube.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AutoplayQueuePolicyTest {
    private fun video(id: String) = Video(
        id = id,
        title = id,
        channelId = null,
        channelName = null,
        thumbnailUrl = null,
        durationSeconds = null,
        url = "https://www.youtube.com/watch?v=$id"
    )

    @Test fun returnsTheNextItemInVisibleOrder() {
        val items = listOf(video("a"), video("c"), video("b"))
        assertEquals("c", AutoplayQueuePolicy.nextVideo(items, "a", 0)?.id)
        assertEquals("b", AutoplayQueuePolicy.nextVideo(items, "c", 1)?.id)
    }

    @Test fun repairsAStaleIndexUsingTheCurrentVideoId() {
        val items = listOf(video("a"), video("b"), video("c"))
        assertEquals("c", AutoplayQueuePolicy.nextVideo(items, "b", 0)?.id)
    }

    @Test fun recommendationRailContinuesAfterTheTappedRecommendationInRailOrder() {
        val recommendations = listOf(video("current"), video("rec-1"), video("rec-2"))
        assertEquals("rec-2", AutoplayQueuePolicy.nextVideo(recommendations, "rec-1", 1)?.id)
    }

    @Test fun doesNotLoopWhenTheCurrentItemIsLast() {
        val items = listOf(video("a"), video("b"))
        assertNull(AutoplayQueuePolicy.nextVideo(items, "b", 1))
    }

    @Test fun returnsNullWhenCurrentVideoIsNotInTheVisibleList() {
        assertNull(AutoplayQueuePolicy.nextVideo(listOf(video("a")), "missing", 0))
    }
}
