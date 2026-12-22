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
        val streams = listOf(stream(2160), stream(900), stream(720))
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

    @Test fun defaultsToFirstAdaptiveOptionWhenAvailable() {
        val adaptive = StreamVariant(
            "https://example.invalid/master.m3u8",
            "application/x-mpegURL",
            null,
            null,
            false,
            deliveryType = DeliveryType.HLS
        )
        val streams = listOf(adaptive, stream(2160), stream(1080), stream(720))
        assertEquals(0, StreamVariantSelector.selectIndex(streams, null))
        assertEquals(DeliveryType.HLS, streams[StreamVariantSelector.selectIndex(streams, null)].deliveryType)
    }

    @Test fun defaultsToAdaptiveDashWhenAvailable() {
        val adaptiveDash = StreamVariant(
            "https://example.invalid/manifest.mpd",
            "application/dash+xml",
            null,
            null,
            false,
            deliveryType = DeliveryType.DASH
        )
        val streams = listOf(adaptiveDash, stream(2160), stream(1080))
        val selected = streams[StreamVariantSelector.selectIndex(streams, null)]
        assertEquals(DeliveryType.DASH, selected.deliveryType)
        assertEquals("application/dash+xml", selected.mimeType)
    }

    @Test fun emptyStreamsHaveNoSelection() {
        assertEquals(-1, StreamVariantSelector.selectIndex(emptyList(), 1080))
    }
}
