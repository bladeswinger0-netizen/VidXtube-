package app.vidxtube.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class ResumePositionPolicyTest {
    @Test fun preservesAValidResumePosition() {
        assertEquals(120_000L, ResumePositionPolicy.fromHistory(120_000L, 600_000L))
    }

    @Test fun restartsNearCompletedVideos() {
        assertEquals(0L, ResumePositionPolicy.fromHistory(590_000L, 600_000L))
    }

    @Test fun restartsAtTheCompletionThreshold() {
        assertEquals(0L, ResumePositionPolicy.fromHistory(585_000L, 600_000L))
    }

    @Test fun preservesPositionWhenDurationIsUnknown() {
        assertEquals(590_000L, ResumePositionPolicy.fromHistory(590_000L, null))
    }

    @Test fun clampsNegativeValuesAndThreshold() {
        assertEquals(0L, ResumePositionPolicy.fromHistory(-20L, 600_000L))
        assertEquals(25L, ResumePositionPolicy.fromHistory(25L, 100L, -5L))
    }
}
