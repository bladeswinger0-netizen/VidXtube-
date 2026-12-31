package app.vidxtube.core.player.organ

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Owns the mutual-exclusion handshake between VidxLY and Swarlyx.
 *
 * The coordinator deliberately does not construct or own ExoPlayer instances.
 * Existing Media3/SABR playback services remain the playback engines; callers
 * provide pause/resume actions so a morph cannot start the destination organ
 * before the source organ has yielded audio focus.
 */
enum class MediaOrgan { VIDXLY, SWARLYX }

data class OrganPlaybackState(
    val activeOrgan: MediaOrgan = MediaOrgan.VIDXLY,
    val transitionInProgress: Boolean = false,
    val generation: Long = 0L
)

class OrganPlaybackCoordinator(initialOrgan: MediaOrgan = MediaOrgan.VIDXLY) {
    private val transitionMutex = Mutex()
    private val mutableState = MutableStateFlow(OrganPlaybackState(activeOrgan = initialOrgan))
    val state: StateFlow<OrganPlaybackState> = mutableState.asStateFlow()

    /**
     * Serializes organ changes. [yieldSource] must pause/dock the current
     * organ; [activateDestination] may resume the destination only after the
     * source has yielded. A failed handoff leaves the previous organ active.
     */
    suspend fun morph(
        destination: MediaOrgan,
        yieldSource: suspend (MediaOrgan, MediaOrgan) -> Unit,
        activateDestination: suspend (MediaOrgan, MediaOrgan) -> Unit
    ): Boolean = transitionMutex.withLock {
        val source = mutableState.value.activeOrgan
        if (source == destination) return@withLock false

        check(mutableState.value.generation < Long.MAX_VALUE) {
            "Organ playback generation exhausted"
        }
        val generation = mutableState.value.generation + 1L
        mutableState.value = OrganPlaybackState(source, true, generation)
        try {
            yieldSource(source, destination)
            activateDestination(source, destination)
            mutableState.value = OrganPlaybackState(destination, false, generation)
            true
        } catch (failure: Throwable) {
            mutableState.value = OrganPlaybackState(source, false, generation)
            throw failure
        }
    }
}
