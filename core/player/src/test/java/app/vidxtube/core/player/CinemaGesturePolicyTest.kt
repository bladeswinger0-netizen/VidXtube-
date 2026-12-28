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
}
