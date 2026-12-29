package app.vidxtube

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChronoDiscPolicyTest {
    @Test fun angleMapsAroundTheFullCircle() {
        assertEquals(0L, ChronoDiscPolicy.targetMs(0f, 120_000L))
        assertEquals(30_000L, ChronoDiscPolicy.targetMs(90f, 120_000L))
        assertEquals(60_000L, ChronoDiscPolicy.targetMs(180f, 120_000L))
        assertEquals(90_000L, ChronoDiscPolicy.targetMs(270f, 120_000L))
    }

    @Test fun angleWrapsAcrossZeroAndClampsToDuration() {
        assertEquals(119_666L, ChronoDiscPolicy.targetMs(-1f, 120_000L))
        assertEquals(0L, ChronoDiscPolicy.targetMs(360f, 120_000L))
    }

    @Test fun invalidDurationOrAngleCannotSeek() {
        assertNull(ChronoDiscPolicy.targetMs(90f, 0L))
        assertNull(ChronoDiscPolicy.targetMs(Float.NaN, 1000L))
        assertNull(ChronoDiscPolicy.targetMs(Float.POSITIVE_INFINITY, 1000L))
    }

    @Test fun progressIsBoundedForStalePlayheads() {
        assertEquals(0f, ChronoDiscPolicy.progress(-1L, 1000L), 0f)
        assertEquals(1f, ChronoDiscPolicy.progress(2000L, 1000L), 0f)
        assertEquals(0f, ChronoDiscPolicy.progress(100L, 0L), 0f)
    }
}
