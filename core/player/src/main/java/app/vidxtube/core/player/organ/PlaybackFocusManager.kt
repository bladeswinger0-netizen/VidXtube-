package app.vidxtube.core.player.organ

import androidx.media3.session.MediaController
import java.util.concurrent.atomic.AtomicBoolean

/** Coordinates focus between the two independent organ sessions without cross-callback recursion. */
object PlaybackFocusManager {
    @Volatile private var vidxlyController: MediaController? = null
    @Volatile private var swarlyxController: MediaController? = null
    private val pausingPeer = AtomicBoolean(false)

    @Synchronized
    fun registerVidxly(controller: MediaController?) {
        vidxlyController = controller
    }

    @Synchronized
    fun registerSwarlyx(controller: MediaController?) {
        swarlyxController = controller
    }

    fun onVidxlyPlaybackStarting() {
        pausePeerSafely(swarlyxController)
    }

    fun onSwarlyxPlaybackStarting() {
        pausePeerSafely(vidxlyController)
    }

    private fun pausePeerSafely(target: MediaController?) {
        val peer = target ?: return
        if (!pausingPeer.compareAndSet(false, true)) return
        try {
            runCatching {
                if (peer.isConnected && (peer.isPlaying || peer.playWhenReady)) {
                    peer.pause()
                }
            }
        } finally {
            pausingPeer.set(false)
        }
    }
}
