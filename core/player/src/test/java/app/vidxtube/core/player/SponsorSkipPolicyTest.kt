package app.vidxtube.core.player

import org.junit.Assert.assertEquals
import org.junit.Test

class SponsorSkipPolicyTest {
    @Test fun sortsAndMergesOverlappingOrTouchingRanges() {
        assertEquals(
            listOf(10_000L to 40_000L, 60_000L to 70_000L),
            SponsorSkipPolicy.normalize(listOf(
                30.0 to 40.0, 10.0 to 20.0, 18.0 to 30.0, 60.0 to 70.0
            ))
        )
    }

    @Test fun rejectsMalformedNonFiniteAndOverflowingRanges() {
        assertEquals(
            listOf(5_000L to 9_000L),
            SponsorSkipPolicy.normalize(listOf(
                -1.0 to 2.0, 4.0 to 4.0, 8.0 to 3.0,
                Double.NaN to 4.0, 2.0 to Double.POSITIVE_INFINITY,
                1.0e300 to 1.0e301, 5.0 to 9.0
            ))
        )
    }

    @Test fun emptyAndInvalidInputsProduceNoSkipRanges() {
        assertEquals(emptyList<Pair<Long, Long>>(), SponsorSkipPolicy.normalize(emptyList()))
        assertEquals(emptyList<Pair<Long, Long>>(), SponsorSkipPolicy.normalize(listOf(
            -5.0 to -1.0, 10.0 to 10.0, Double.NEGATIVE_INFINITY to 20.0
        )))
    }
}
