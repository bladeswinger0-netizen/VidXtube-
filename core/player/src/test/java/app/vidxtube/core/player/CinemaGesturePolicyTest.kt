package app.vidxtube.core.player

import org.junit.Assert.assertEquals
import org.junit.Test

class CinemaGesturePolicyTest {
    @Test fun holdUsesTwoTimesSpeed() {
        assertEquals(2f, CinemaGesturePolicy.HOLD_WARP_SPEED, 0f)
    }

    @Test fun restoresThePreviousPlaybackSpeed() {
        assertEquals(1.25f, CinemaGesturePolicy.restoreSpeed(1.25f), 0f)
        assertEquals(0.75f, CinemaGesturePolicy.restoreSpeed(0.75f), 0f)
    }

    @Test fun clampsInvalidlyExtremePreviousSpeeds() {
        assertEquals(0.25f, CinemaGesturePolicy.restoreSpeed(0f), 0f)
        assertEquals(4f, CinemaGesturePolicy.restoreSpeed(8f), 0f)
        assertEquals(1f, CinemaGesturePolicy.restoreSpeed(Float.NaN), 0f)
    }

    @Test fun verticalGestureRaisesAndLowersNormalizedLevel() {
        assertEquals(0.75f, CinemaGesturePolicy.adjustLevel(0.5f, -250f, 1000f), 0f)
        assertEquals(0.25f, CinemaGesturePolicy.adjustLevel(0.5f, 250f, 1000f), 0f)
    }

    @Test fun verticalGestureClampsAndRejectsInvalidGeometry() {
        assertEquals(1f, CinemaGesturePolicy.adjustLevel(0.9f, -500f, 1000f), 0f)
        assertEquals(0f, CinemaGesturePolicy.adjustLevel(0.1f, 500f, 1000f), 0f)
        assertEquals(0f, CinemaGesturePolicy.adjustLevel(Float.NaN, 10f, 100f), 0f)
        assertEquals(0f, CinemaGesturePolicy.adjustLevel(0.5f, 10f, 0f), 0f)
    }
    @Test fun sponsorTimelineRangeNormalizesValidSegment() {
        val range = CinemaGesturePolicy.timelineRange(20.0, 40.0, 100_000L)!!
        assertEquals(0.2f, range.first, 0.0001f)
        assertEquals(0.4f, range.second, 0.0001f)
    }

    @Test fun sponsorTimelineRangeClipsSegmentAtDuration() {
        val range = CinemaGesturePolicy.timelineRange(80.0, 140.0, 100_000L)!!
        assertEquals(0.8f, range.first, 0.0001f)
        assertEquals(1f, range.second, 0.0001f)
    }

    @Test fun sponsorTimelineRangeRejectsInvalidAndOutOfBoundsSegments() {
        assertEquals(null, CinemaGesturePolicy.timelineRange(100.0, 120.0, 100_000L))
        assertEquals(null, CinemaGesturePolicy.timelineRange(20.0, 20.0, 100_000L))
        assertEquals(null, CinemaGesturePolicy.timelineRange(-1.0, 5.0, 100_000L))
        assertEquals(null, CinemaGesturePolicy.timelineRange(Double.NaN, 5.0, 100_000L))
        assertEquals(null, CinemaGesturePolicy.timelineRange(1.0, 5.0, 0L))
    }

    @Test fun verticalGestureClassificationRejectsTapAndHorizontalMovement() {
        assertEquals(0, CinemaGesturePolicy.verticalGestureMode(100f, 40f, 20f, 400f, 10f))
        assertEquals(0, CinemaGesturePolicy.verticalGestureMode(100f, 0f, 10f, 400f, 10f))
        assertEquals(0, CinemaGesturePolicy.verticalGestureMode(500f, 0f, 80f, 400f, 10f))
    }

    @Test fun verticalGestureClassificationSeparatesBrightnessAndVolumeHalves() {
        assertEquals(1, CinemaGesturePolicy.verticalGestureMode(100f, 2f, -80f, 400f, 10f))
        assertEquals(2, CinemaGesturePolicy.verticalGestureMode(300f, 2f, 80f, 400f, 10f))
    }

    @Test fun chapterSeekTargetRejectsInvalidAndOutOfDurationMetadata() {
        assertEquals(25_000L, CinemaGesturePolicy.chapterSeekTargetMs(25, 100_000L))
        assertEquals(null, CinemaGesturePolicy.chapterSeekTargetMs(-1, 100_000L))
        assertEquals(null, CinemaGesturePolicy.chapterSeekTargetMs(100, 100_000L))
        assertEquals(null, CinemaGesturePolicy.chapterSeekTargetMs(1, 0L))
    }

    @Test fun activeChapterUsesLatestValidStartAtOrBeforePosition() {
        assertEquals(30, CinemaGesturePolicy.activeChapterStart(
            listOf(60, 0, 30, 30, -1, 120), 45_000L, 100_000L
        ))
        assertEquals(0, CinemaGesturePolicy.activeChapterStart(listOf(0, 30), 0L, 100_000L))
        assertEquals(null, CinemaGesturePolicy.activeChapterStart(listOf(30), 10_000L, 100_000L))
        assertEquals(null, CinemaGesturePolicy.activeChapterStart(listOf(0), 0L, 0L))
    }

    @Test fun chapterPositionNormalizesAndRejectsInvalidStarts() {
        assertEquals(0.25f, CinemaGesturePolicy.chapterPosition(25, 100_000L)!!, 0.0001f)
        assertEquals(null, CinemaGesturePolicy.chapterPosition(-1, 100_000L))
        assertEquals(null, CinemaGesturePolicy.chapterPosition(100, 100_000L))
        assertEquals(null, CinemaGesturePolicy.chapterPosition(1, 0L))
    }

}
