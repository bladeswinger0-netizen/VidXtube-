package app.vidxtube

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HorizonCapsuleGesturePolicyTest {
    @Test fun upwardSwipeExpandsAndOtherDirectionsDoNot() {
        assertTrue(HorizonCapsuleGesturePolicy.shouldExpand(-25f))
        assertFalse(HorizonCapsuleGesturePolicy.shouldExpand(-24f))
        assertFalse(HorizonCapsuleGesturePolicy.shouldExpand(80f))
    }

    @Test fun horizontalSwipeMapsToBoundedPlaybackPosition() {
        // The policy maps 32% of the media duration across one full capsule width.
        assertEquals(56_400L, HorizonCapsuleGesturePolicy.seekTarget(50_000L, 100_000L, 100f, 500f))
        assertEquals(43_600L, HorizonCapsuleGesturePolicy.seekTarget(50_000L, 100_000L, -100f, 500f))
        assertEquals(100_000L, HorizonCapsuleGesturePolicy.seekTarget(99_000L, 100_000L, 500f, 500f))
        assertEquals(0L, HorizonCapsuleGesturePolicy.seekTarget(1_000L, 100_000L, -500f, 500f))
    }

    @Test fun invalidAndTinyGesturesAreIgnored() {
        assertNull(HorizonCapsuleGesturePolicy.seekTarget(0L, 0L, 100f, 500f))
        assertNull(HorizonCapsuleGesturePolicy.seekTarget(0L, 100L, 2f, 500f))
        assertNull(HorizonCapsuleGesturePolicy.seekTarget(0L, 100L, 100f, 0f))
    }
}
