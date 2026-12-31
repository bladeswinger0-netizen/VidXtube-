package app.vidxtube.core.player.organ

import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OrganPlaybackCoordinatorTest {
    @Test
    fun coordinatorCanRestoreSwarlyxAsTheInitialOrgan() {
        val coordinator = OrganPlaybackCoordinator(MediaOrgan.SWARLYX)
        assertEquals(MediaOrgan.SWARLYX, coordinator.state.value.activeOrgan)
    }

    @Test
    fun morphYieldsSourceBeforeActivatingDestination() = runBlocking {
        val coordinator = OrganPlaybackCoordinator()
        val events = mutableListOf<String>()

        val changed = coordinator.morph(
            destination = MediaOrgan.SWARLYX,
            yieldSource = { from, to -> events += "yield:$from:$to" },
            activateDestination = { from, to -> events += "activate:$from:$to" }
        )

        assertTrue(changed)
        assertEquals(
            listOf("yield:VIDXLY:SWARLYX", "activate:VIDXLY:SWARLYX"),
            events
        )
        assertEquals(MediaOrgan.SWARLYX, coordinator.state.value.activeOrgan)
        assertFalse(coordinator.state.value.transitionInProgress)
    }

    @Test
    fun failedHandoffKeepsSourceOrganActive() = runBlocking {
        val coordinator = OrganPlaybackCoordinator()

        runCatching {
            coordinator.morph(
                destination = MediaOrgan.SWARLYX,
                yieldSource = { _, _ -> error("pause failed") },
                activateDestination = { _, _ -> error("must not activate") }
            )
        }

        assertEquals(MediaOrgan.VIDXLY, coordinator.state.value.activeOrgan)
        assertFalse(coordinator.state.value.transitionInProgress)
    }

    @Test
    fun destinationActivationFailureRestoresSourceAndAllowsRecovery() = runBlocking {
        val coordinator = OrganPlaybackCoordinator()
        val failure = runCatching {
            coordinator.morph(
                destination = MediaOrgan.SWARLYX,
                yieldSource = { _, _ -> },
                activateDestination = { _, _ -> error("destination service unavailable") }
            )
        }.exceptionOrNull()

        assertTrue(failure is IllegalStateException)
        assertEquals(MediaOrgan.VIDXLY, coordinator.state.value.activeOrgan)
        assertFalse(coordinator.state.value.transitionInProgress)

        val recovered = coordinator.morph(
            destination = MediaOrgan.SWARLYX,
            yieldSource = { _, _ -> },
            activateDestination = { _, _ -> }
        )
        assertTrue(recovered)
        assertEquals(MediaOrgan.SWARLYX, coordinator.state.value.activeOrgan)
    }

    @Test
    fun cancellationDuringHandoffRestoresSourceAndCanRetry() = runBlocking {
        val coordinator = OrganPlaybackCoordinator()
        val cancelled = kotlinx.coroutines.CancellationException("transition cancelled")
        val first = runCatching {
            coordinator.morph(
                destination = MediaOrgan.SWARLYX,
                yieldSource = { _, _ -> throw cancelled },
                activateDestination = { _, _ -> error("destination must not activate") }
            )
        }.exceptionOrNull()

        assertTrue(first is kotlinx.coroutines.CancellationException)
        assertEquals(MediaOrgan.VIDXLY, coordinator.state.value.activeOrgan)
        assertFalse(coordinator.state.value.transitionInProgress)

        val retried = coordinator.morph(
            destination = MediaOrgan.SWARLYX,
            yieldSource = { _, _ -> },
            activateDestination = { _, _ -> }
        )
        assertTrue(retried)
        assertEquals(MediaOrgan.SWARLYX, coordinator.state.value.activeOrgan)
    }

    @Test
    fun concurrentMorphRequestsAreSerializedWithoutOverlappingHandoffs() = runBlocking {
        val coordinator = OrganPlaybackCoordinator()
        val events = mutableListOf<String>()
        val first = this.launch {
            coordinator.morph(
                destination = MediaOrgan.SWARLYX,
                yieldSource = { _, _ -> events += "yield-1" },
                activateDestination = { _, _ -> events += "activate-1" }
            )
        }
        val second = this.launch {
            coordinator.morph(
                destination = MediaOrgan.VIDXLY,
                yieldSource = { _, _ -> events += "yield-2" },
                activateDestination = { _, _ -> events += "activate-2" }
            )
        }
        first.join()
        second.join()

        assertEquals(listOf("yield-1", "activate-1", "yield-2", "activate-2"), events)
        assertEquals(MediaOrgan.VIDXLY, coordinator.state.value.activeOrgan)
        assertFalse(coordinator.state.value.transitionInProgress)
        assertEquals(2L, coordinator.state.value.generation)
    }

    @Test
    fun morphingToActiveOrganIsNoOp() = runBlocking {
        val coordinator = OrganPlaybackCoordinator()
        val changed = coordinator.morph(
            destination = MediaOrgan.VIDXLY,
            yieldSource = { _, _ -> error("must not yield") },
            activateDestination = { _, _ -> error("must not activate") }
        )
        assertFalse(changed)
    }
}
