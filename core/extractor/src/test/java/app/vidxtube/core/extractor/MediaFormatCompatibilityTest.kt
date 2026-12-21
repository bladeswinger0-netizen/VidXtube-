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
}
