package app.vidxtube.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AudioQueuePolicyTest {
    @Test fun advancesInQueueOrder() {
        assertEquals(2, AudioQueuePolicy.nextIndex(3, 1, AudioRepeatMode.OFF))
    }

    @Test fun doesNotWrapWhenRepeatIsOff() {
        assertNull(AudioQueuePolicy.nextIndex(3, 2, AudioRepeatMode.OFF))
    }

    @Test fun wrapsOnlyWhenRepeatAllIsEnabled() {
        assertEquals(0, AudioQueuePolicy.nextIndex(3, 2, AudioRepeatMode.ALL))
    }

    @Test fun repeatOneKeepsTheCurrentTrack() {
        assertEquals(1, AudioQueuePolicy.nextIndex(3, 1, AudioRepeatMode.ONE))
    }

    @Test fun repeatAllUsesNativeRepeatForASingleTrackQueue() {
        assertEquals(true, AudioQueuePolicy.shouldRepeatCurrent(1, AudioRepeatMode.ALL))
        assertEquals(false, AudioQueuePolicy.shouldRepeatCurrent(2, AudioRepeatMode.ALL))
        assertEquals(false, AudioQueuePolicy.shouldRepeatCurrent(0, AudioRepeatMode.ALL))
    }

    @Test fun repeatOneUsesNativeRepeatForAnyNonEmptyQueue() {
        assertEquals(true, AudioQueuePolicy.shouldRepeatCurrent(3, AudioRepeatMode.ONE))
        assertEquals(false, AudioQueuePolicy.shouldRepeatCurrent(0, AudioRepeatMode.ONE))
        assertEquals(false, AudioQueuePolicy.shouldRepeatCurrent(3, AudioRepeatMode.OFF))
    }

    @Test fun followsAnExplicitShuffleOrder() {
        val order = listOf(2, 0, 1)
        assertEquals(1, AudioQueuePolicy.nextIndex(3, 0, AudioRepeatMode.OFF, order))
    }

    @Test fun ignoresAnInvalidShuffleOrder() {
        assertEquals(2, AudioQueuePolicy.nextIndex(3, 1, AudioRepeatMode.OFF, listOf(1, 1, 2)))
    }

    @Test fun previousRestartsCurrentTrackAfterThreshold() {
        assertEquals(1, AudioQueuePolicy.previousIndex(3, 1, 5_000))
    }

    @Test fun previousMovesBackWhenNearTrackStart() {
        assertEquals(0, AudioQueuePolicy.previousIndex(3, 1, 500))
    }

    @Test fun previousUsesShuffleOrder() {
        assertEquals(2, AudioQueuePolicy.previousIndex(3, 0, 0, shuffleOrder = listOf(2, 0, 1)))
    }

    @Test fun unavailableTrackSkipsForwardWithoutRepeatingFailedItems() {
        assertEquals(2, AudioQueuePolicy.nextAfterFailure(4, 1, AudioRepeatMode.ALL, attemptedIndices = setOf(0)))
    }

    @Test fun unavailableTrackWrapsOnlyForRepeatAll() {
        assertEquals(0, AudioQueuePolicy.nextAfterFailure(3, 2, AudioRepeatMode.ALL))
        assertNull(AudioQueuePolicy.nextAfterFailure(3, 2, AudioRepeatMode.OFF))
    }

    @Test fun unavailableTrackUsesValidatedShuffleOrder() {
        assertEquals(1, AudioQueuePolicy.nextAfterFailure(3, 0, AudioRepeatMode.ALL, listOf(2, 0, 1)))
        assertEquals(1, AudioQueuePolicy.nextAfterFailure(3, 0, AudioRepeatMode.ALL, listOf(0, 0, 1)))
    }

    @Test fun unavailableQueueTerminatesWhenEveryOtherTrackFailed() {
        assertNull(AudioQueuePolicy.nextAfterFailure(3, 1, AudioRepeatMode.ALL, attemptedIndices = setOf(0, 2)))
        assertNull(AudioQueuePolicy.nextAfterFailure(1, 0, AudioRepeatMode.ALL))
    }

    @Test fun invalidCurrentIndexHasNoNextOrPrevious() {
        assertNull(AudioQueuePolicy.nextIndex(2, -1, AudioRepeatMode.ALL))
        assertNull(AudioQueuePolicy.previousIndex(2, 3, 0))
    }
    @Test fun previousRestartsAtAndAfterTheThreeSecondBoundary() {
        assertEquals(1, AudioQueuePolicy.previousIndex(3, 1, 3_000))
        assertEquals(1, AudioQueuePolicy.previousIndex(3, 1, 3_001))
    }

    @Test fun previousAtTrackStartDoesNotWrapWhenRepeatIsOff() {
        assertNull(AudioQueuePolicy.previousIndex(3, 0, 0))
    }

    @Test fun previousUsesValidatedShuffleAndFallsBackForMalformedOrder() {
        assertEquals(2, AudioQueuePolicy.previousIndex(3, 0, 0, shuffleOrder = listOf(2, 0, 1)))
        assertEquals(0, AudioQueuePolicy.previousIndex(3, 1, 0, shuffleOrder = listOf(1, 1, 2)))
    }

    @Test fun nextHandlesEmptySingletonAndInvalidQueueIndices() {
        assertNull(AudioQueuePolicy.nextIndex(0, 0, AudioRepeatMode.ALL))
        assertNull(AudioQueuePolicy.nextIndex(1, -1, AudioRepeatMode.ALL))
        assertNull(AudioQueuePolicy.nextIndex(1, 0, AudioRepeatMode.OFF))
        assertEquals(0, AudioQueuePolicy.nextIndex(1, 0, AudioRepeatMode.ALL))
    }

    @Test fun failedTrackTraversalHonoursShuffleAndAttemptedEntries() {
        val order = listOf(2, 0, 3, 1)
        assertEquals(3, AudioQueuePolicy.nextAfterFailure(
            queueSize = 4,
            failedIndex = 0,
            repeatMode = AudioRepeatMode.ALL,
            shuffleOrder = order,
            attemptedIndices = setOf(1, 2)
        ))
    }

}
