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
}
