package app.vidxtube.core.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StreamRecoveryPolicyTest {
    @Test fun onlyStartsFreshExtractionBeforeAnyRecoveryAttempt() {
        assertEquals(true, StreamRecoveryPolicy.canStartFreshExtraction(0))
        assertEquals(false, StreamRecoveryPolicy.canStartFreshExtraction(1))
        assertEquals(false, StreamRecoveryPolicy.canStartFreshExtraction(3))
    }

    @Test fun allowsTwoFallbacksAfterTheFreshExtraction() {
        assertEquals(2, StreamRecoveryPolicy.nextFallbackAttemptCount(1, true))
        assertEquals(3, StreamRecoveryPolicy.nextFallbackAttemptCount(2, true))
    }

    @Test fun stopsWhenTheThreeAttemptBudgetIsExhausted() {
        assertNull(StreamRecoveryPolicy.nextFallbackAttemptCount(3, true))
        assertNull(StreamRecoveryPolicy.nextFallbackAttemptCount(4, true))
    }

    @Test fun doesNotConsumeAnAttemptWhenNoFallbackExists() {
        assertNull(StreamRecoveryPolicy.nextFallbackAttemptCount(1, false))
        assertNull(StreamRecoveryPolicy.nextFallbackAttemptCount(2, false))
    }

    @Test fun rejectsUninitializedOrInvalidAttemptCounts() {
        assertNull(StreamRecoveryPolicy.nextFallbackAttemptCount(0, true))
        assertNull(StreamRecoveryPolicy.nextFallbackAttemptCount(-1, true))
    }
}
