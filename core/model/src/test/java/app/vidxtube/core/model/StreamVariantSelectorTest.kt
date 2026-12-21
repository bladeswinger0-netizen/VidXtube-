package app.vidxtube.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class StreamVariantSelectorTest {
    private fun stream(height: Int, fps: Int = 30) =
        StreamVariant("https://example.invalid/$height-$fps", "video/mp4", height, 1_000_000L, false, frameRate = fps)

    @Test fun exactResolutionIsPreservedAfterRefresh() {
        val streams = listOf(stream(2160), stream(1080), stream(720))
        assertEquals(1, StreamVariantSelector.selectIndex(streams, 1080))
    }

    @Test fun prefersNearestLowerResolutionWhenExactIsUnavailable() {
        val streams = listOf(stream(2160), stream(1440), stream(720))
        assertEquals(1, StreamVariantSelector.selectIndex(streams, 1080))
    }

    @Test fun fallsBackToNearestHigherWhenNoLowerResolutionExists() {
        val streams = listOf(stream(2160), stream(1440))
        assertEquals(1, StreamVariantSelector.selectIndex(streams, 1080))
    }

    @Test fun prefersHigherFrameRateAtTheSameResolution() {
        val streams = listOf(stream(1080, 30), stream(1080, 60), stream(720, 60))
        assertEquals(1, StreamVariantSelector.selectIndex(streams, 1080))
    }

    @Test fun emptyStreamsHaveNoSelection() {
        assertEquals(-1, StreamVariantSelector.selectIndex(emptyList(), 1080))
    }
}
