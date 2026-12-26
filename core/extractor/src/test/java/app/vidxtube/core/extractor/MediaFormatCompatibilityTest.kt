package app.vidxtube.core.extractor

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaFormatCompatibilityTest {
    @Test fun matchesMp4AndWebmContainers() {
        assertTrue(MediaFormatCompatibility.canMerge("video/mp4", "audio/mp4"))
        assertTrue(MediaFormatCompatibility.canMerge("video/webm", "audio/webm"))
    }

    @Test fun rejectsMismatchedContainers() {
        assertFalse(MediaFormatCompatibility.canMerge("video/mp4", "audio/webm"))
        assertFalse(MediaFormatCompatibility.canMerge("video/webm", "audio/mp4"))
    }

    @Test fun rejectsMissingOrWrongMediaTypes() {
        assertFalse(MediaFormatCompatibility.canMerge(null, "audio/mp4"))
        assertFalse(MediaFormatCompatibility.canMerge("video/mp4", null))
        assertFalse(MediaFormatCompatibility.canMerge("audio/mp4", "audio/mp4"))
        assertFalse(MediaFormatCompatibility.canMerge("video/mp4", "video/mp4"))
    }

    @Test fun acceptsKnownCodecsForTheirContainers() {
        assertTrue(MediaFormatCompatibility.canMerge("video/mp4", "audio/mp4", "avc1.640028", "mp4a.40.2"))
        assertTrue(MediaFormatCompatibility.canMerge("video/webm", "audio/webm", "vp09.00.51.08", "opus"))
    }

    @Test fun rejectsKnownCodecContainerContradictions() {
        assertFalse(MediaFormatCompatibility.canMerge("video/webm", "audio/webm", "avc1.640028", "opus"))
        assertFalse(MediaFormatCompatibility.canMerge("video/mp4", "audio/mp4", "avc1.640028", "opus"))
        assertFalse(MediaFormatCompatibility.canMerge("video/webm", "audio/webm", "vp09.00.51.08", "mp4a.40.2"))
    }


    @Test fun normalizesMimeParametersAndMatroskaAliases() {
        assertTrue(MediaFormatCompatibility.canMerge(
            "video/mp4; codecs=avc1.640028", "audio/mp4; codecs=mp4a.40.2",
            "avc1.640028", "mp4a.40.2"
        ))
        assertTrue(MediaFormatCompatibility.canMerge(
            "video/x-matroska", "audio/x-matroska", "avc1.640028", "mp4a.40.2"
        ))
    }

    @Test fun rejectsUnknownOrUnsupportedContainers() {
        assertFalse(MediaFormatCompatibility.canMerge("video/unknown", "audio/unknown"))
        assertFalse(MediaFormatCompatibility.canMerge("video/ogg", "audio/ogg"))
        assertFalse(MediaFormatCompatibility.canMerge("video/mp4", "audio/aac"))
    }

    @Test fun rejectsCodecFamiliesThatDoNotBelongToSupportedContainer() {
        assertFalse(MediaFormatCompatibility.canMerge("video/mp4", "audio/mp4", "vp09.00.51.08", "mp4a.40.2"))
        assertFalse(MediaFormatCompatibility.canMerge("video/webm", "audio/webm", "avc1.640028", "opus"))
    }

    @Test fun leavesUnknownCodecLabelsToMedia3() {
        assertTrue(MediaFormatCompatibility.canMerge("video/mp4", "audio/mp4", "vendor-video", "vendor-audio"))
    }
}
