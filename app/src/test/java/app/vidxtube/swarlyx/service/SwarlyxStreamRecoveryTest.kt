package app.vidxtube.swarlyx.service

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class SwarlyxStreamRecoveryTest {
    @Test fun refreshReappliesOnceAndOnlyForExpiredCodes() = runBlocking {
        var resolved = 0
        var applied = 0
        assertTrue(SwarlyxStreamRecovery.refresh(403, { resolved++; "fresh" }, { assertEquals("fresh", it); applied++ }))
        assertEquals(1, resolved)
        assertEquals(1, applied)
        assertFalse(SwarlyxStreamRecovery.refresh(500, { error("must not run") }, {}))
    }

    @Test fun refreshRetriesOrdinaryFailureWithinBound() = runBlocking {
        var attempts = 0
        var applied = false
        assertTrue(SwarlyxStreamRecovery.refresh(410, {
            attempts++
            if (attempts == 1) error("temporary extraction failure")
            "fresh"
        }, { applied = it == "fresh" }))
        assertEquals(2, attempts)
        assertTrue(applied)
    }

    @Test fun refreshPropagatesCancellationInsteadOfRetrying() = runBlocking {
        var attempts = 0
        val job = async {
            SwarlyxStreamRecovery.refresh(403, {
                attempts++
                throw CancellationException("test cancellation")
            }, {})
        }
        try {
            job.await()
            fail("Cancellation must propagate")
        } catch (_: CancellationException) {
            assertEquals(1, attempts)
        }
    }
}
