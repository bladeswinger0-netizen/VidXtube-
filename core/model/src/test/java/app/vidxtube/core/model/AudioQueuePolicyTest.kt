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

    @Test fun invalidCurrentIndexHasNoNextOrPrevious() {
        assertNull(AudioQueuePolicy.nextIndex(2, -1, AudioRepeatMode.ALL))
        assertNull(AudioQueuePolicy.previousIndex(2, 3, 0))
    }
}
