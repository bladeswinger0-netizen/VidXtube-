package app.vidxtube.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StreamVariantSelectorTest {
    private fun stream(height: Int, fps: Int = 30) =
        StreamVariant("https://example.invalid/$height-$fps", "video/mp4", height, 1_000_000L, false, frameRate = fps)

    @Test fun nonStandardSourceHeightsMapToStandardQualityTiers() {
        assertEquals(1440, StreamVariantSelector.standardQualityHeight(1608))
        assertEquals("1440p", StreamVariantSelector.standardQualityLabel(1608))
        assertEquals("1080p", StreamVariantSelector.standardQualityLabel(1080))
        assertEquals("720p", StreamVariantSelector.standardQualityLabel(720))
        assertEquals(null, StreamVariantSelector.standardQualityHeight(120))
        assertEquals(null, StreamVariantSelector.standardQualityLabel(120))
        assertEquals(null, StreamVariantSelector.standardQualityHeight(null))
        assertEquals(null, StreamVariantSelector.standardQualityLabel(null))
    }

    @Test fun qualityOptionsKeepEveryAvailableRenditionIncludingSameTierVariants() {
        val adaptive = StreamVariant(
            "https://example.invalid/manifest.mpd", "application/dash+xml",
            null, null, false, deliveryType = DeliveryType.DASH
        )
        val streams = listOf(
            adaptive,
            stream(2160, 30),
            stream(1608, 30),
            stream(1440, 60),
            stream(1080, 60),
            stream(1080, 30),
            stream(720, 30),
            stream(120, 30)
        )
        val options = StreamVariantSelector.qualityOptionIndices(streams)
        assertEquals(listOf(0, 1, 3, 2, 4, 5, 6), options)
        assertEquals(listOf(2160, 1440, 1440, 1080, 1080, 720),
            options.drop(1).map { StreamVariantSelector.standardQualityHeight(streams[it].height) })
        assertEquals(false, options.any { streams[it].height == 120 })
    }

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

    @Test fun autoPrefersAdaptiveDashEvenWhenExtractorListsFixedStreamsFirst() {
        val streams = listOf(
            stream(720),
            StreamVariant("https://example.invalid/master.m3u8", "application/x-mpegURL", null, null, false, deliveryType = DeliveryType.HLS),
            StreamVariant("https://example.invalid/manifest.mpd", "application/dash+xml", null, null, false, deliveryType = DeliveryType.DASH),
            stream(2160)
        )
        assertEquals(2, StreamVariantSelector.autoIndex(streams))
        assertEquals(2, StreamVariantSelector.selectIndex(streams, null))
    }

    @Test fun autoChoosesHighestUsableFixedRenditionWhenNoAdaptiveManifestExists() {
        val malformedUnknown = StreamVariant("https://example.invalid/unknown", "video/mp4", null, 1L, false)
        val streams = listOf(stream(720), malformedUnknown, stream(2160), stream(1080))
        assertEquals(2, StreamVariantSelector.autoIndex(streams))
        assertEquals(listOf(2, 3, 0), StreamVariantSelector.qualityOptionIndices(streams))
    }

    @Test fun qualityOptionsDoNotMislabelUnknownProgressiveStreamsAsAdaptive() {
        val unknown = StreamVariant("https://example.invalid/unknown", "video/mp4", null, 1L, false)
        assertEquals(listOf(1), StreamVariantSelector.qualityOptionIndices(listOf(unknown, stream(1080))))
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

    @Test fun adaptiveDashFallsBackToHlsBeforeFixedQuality() {
        val streams = listOf(
            StreamVariant("https://example.invalid/manifest.mpd", "application/dash+xml", null, null, false, deliveryType = DeliveryType.DASH),
            StreamVariant("https://example.invalid/master.m3u8", "application/x-mpegURL", null, null, false, deliveryType = DeliveryType.HLS),
            stream(2160), stream(1080)
        )
        assertEquals(1, StreamVariantSelector.fallbackIndex(streams, 0))
    }

    @Test fun hlsFallsBackToHighestFixedRenditionWhenDashIsUnavailable() {
        val streams = listOf(
            StreamVariant("https://example.invalid/master.m3u8", "application/x-mpegURL", null, null, false, deliveryType = DeliveryType.HLS),
            stream(2160), stream(1080)
        )
        assertEquals(1, StreamVariantSelector.fallbackIndex(streams, 0))
    }

    @Test fun fixedQualityFallsBackToClosestLowerResolution() {
        val streams = listOf(stream(2160), stream(1080), stream(720), stream(480))
        assertEquals(2, StreamVariantSelector.fallbackIndex(streams, 1))
    }

    @Test fun lowestFixedQualityCanFallBackToAdaptiveSource() {
        val streams = listOf(
            StreamVariant("https://example.invalid/master.m3u8", "application/x-mpegURL", null, null, false, deliveryType = DeliveryType.HLS),
            stream(720), stream(480)
        )
        assertEquals(0, StreamVariantSelector.fallbackIndex(streams, 2))
    }

    @Test fun fallbackIsUnavailableForInvalidSelectionOrEmptyList() {
        assertEquals(null, StreamVariantSelector.fallbackIndex(emptyList(), 0))
        assertEquals(null, StreamVariantSelector.fallbackIndex(listOf(stream(720)), 2))
    }

    @Test fun selectionAndRecoveryIgnoreInvalidUrlsAudioAndUnknownVideoStreams() {
        val invalidAdaptive = StreamVariant(
            "", "application/dash+xml", null, null, false, deliveryType = DeliveryType.DASH
        )
        val audio = StreamVariant(
            "https://example.invalid/audio", "audio/mp4", null, 128_000L, true
        )
        val unknown = StreamVariant("https://example.invalid/unknown", "video/mp4", null, 1L, false)
        val invalidHeight = stream(120)
        val valid = stream(720)
        val streams = listOf(invalidAdaptive, audio, unknown, invalidHeight, valid)
        assertEquals(listOf(4), StreamVariantSelector.qualityOptionIndices(streams))
        assertEquals(4, StreamVariantSelector.autoIndex(streams))
        assertEquals(4, StreamVariantSelector.selectIndex(streams, 1080))
        assertEquals(null, StreamVariantSelector.fallbackIndex(listOf(valid, audio, unknown, invalidHeight), 0))
    }

    @Test fun selectionReturnsNoIndexWhenOnlyUnusableStreamsExist() {
        val streams = listOf(
            StreamVariant("", "video/mp4", 1080, 1_000_000L, false),
            StreamVariant("https://example.invalid/audio", "audio/mp4", null, 128_000L, true),
            StreamVariant("https://example.invalid/unknown", "video/mp4", null, 1L, false)
        )
        assertEquals(-1, StreamVariantSelector.autoIndex(streams))
        assertEquals(-1, StreamVariantSelector.selectIndex(streams, 720))
        assertEquals(emptyList<Int>(), StreamVariantSelector.qualityOptionIndices(streams))
    }

    @Test fun emptyStreamsHaveNoSelection() {
        assertEquals(-1, StreamVariantSelector.selectIndex(emptyList(), 1080))
    }
}

class StoryboardPreviewGeometryTest {
    private fun storyboard() = StoryboardPreview(
        urls = listOf("https://example.invalid/sheet-0.jpg", "https://example.invalid/sheet-1.jpg"),
        frameWidth = 160, frameHeight = 90, totalCount = 9,
        durationPerFrameMs = 5_000, framesPerPageX = 3, framesPerPageY = 2
    )

    @Test fun selectsFrameAndCropCoordinates() {
        val bounds = storyboard().frameBoundsAt(20_000)!!
        assertEquals(0, bounds.sheetIndex)
        assertEquals(160, bounds.left)
        assertEquals(90, bounds.top)
        assertEquals(320, bounds.right)
        assertEquals(180, bounds.bottom)
    }

    @Test fun advancesToNextSheetAndClampsPositions() {
        assertEquals(1, storyboard().frameBoundsAt(30_000)!!.sheetIndex)
        assertEquals(storyboard().frameBoundsAt(0), storyboard().frameBoundsAt(-5_000))
        assertEquals(storyboard().frameBoundsAt(45_000), storyboard().frameBoundsAt(99_000))
    }

    @Test fun rejectsInvalidMetadataAndMissingSheets() {
        assertNull(storyboard().copy(frameWidth = 0).frameBoundsAt(0))
        assertNull(storyboard().copy(urls = emptyList()).frameBoundsAt(0))
        assertNull(storyboard().copy(totalCount = 0).frameBoundsAt(0))
        assertNull(storyboard().copy(urls = listOf("https://example.invalid/only.jpg")).frameBoundsAt(30_000))
    }
}
