package app.vidxtube.core.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackContinuityPolicyTest {
    @Test fun snapshotClampsPositionAndPreservesPlayIntent() {
        assertEquals(PlaybackContinuityPolicy.Snapshot(0L, false),
            PlaybackContinuityPolicy.snapshot(-12L, false))
        assertEquals(PlaybackContinuityPolicy.Snapshot(42_500L, true),
            PlaybackContinuityPolicy.snapshot(42_500L, true))
    }

    @Test fun recoveryRequiresSameGenerationMediaAndLivePlayer() {
        assertTrue(PlaybackContinuityPolicy.isCurrentRecovery(4L, 4L, "video-1", "video-1", true))
        assertFalse(PlaybackContinuityPolicy.isCurrentRecovery(3L, 4L, "video-1", "video-1", true))
        assertFalse(PlaybackContinuityPolicy.isCurrentRecovery(4L, 4L, "video-1", "video-2", true))
        assertFalse(PlaybackContinuityPolicy.isCurrentRecovery(4L, 4L, "video-1", "video-1", false))
        assertFalse(PlaybackContinuityPolicy.isCurrentRecovery(4L, 4L, "", "", true))
    }

    @Test fun refreshedCaptionsReplacePreviousPayloadWhenAvailable() {
        assertEquals("[new]", PlaybackContinuityPolicy.captionsForRecovery("[new]", "[old]"))
    }

    @Test fun previousCaptionsSurviveTemporaryEmptyRefresh() {
        assertEquals("[old]", PlaybackContinuityPolicy.captionsForRecovery(" ", "[old]"))
        assertEquals("[old]", PlaybackContinuityPolicy.captionsForRecovery(null, "[old]"))
    }

    @Test fun noCaptionPayloadRemainsAbsent() {
        assertNull(PlaybackContinuityPolicy.captionsForRecovery(null, null))
        assertNull(PlaybackContinuityPolicy.captionsForRecovery("", " "))
    }
}
