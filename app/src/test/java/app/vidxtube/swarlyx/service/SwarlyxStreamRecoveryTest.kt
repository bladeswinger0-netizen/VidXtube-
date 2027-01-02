package app.vidxtube.swarlyx.service

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class SwarlyxStreamRecoveryTest {
    @Test fun refreshReappliesOnceAndOnlyForExpiredCodes() = runBlocking {
        var resolved = 0
        var applied = 0
        assertTrue(SwarlyxStreamRecovery.refresh(403, { resolved++; "fresh" }, { assertEquals("fresh", it); applied++ }))
        assertEquals(1, resolved); assertEquals(1, applied)
        assertFalse(SwarlyxStreamRecovery.refresh(500, { error("must not run") }, {}))
    }
}
