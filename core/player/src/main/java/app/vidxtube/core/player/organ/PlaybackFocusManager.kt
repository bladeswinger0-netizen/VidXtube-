package app.vidxtube.core.player.organ

import android.os.Handler
import android.os.Looper
import androidx.media3.session.MediaController
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Executes a MediaController operation on the exact application looper owned by
 * that controller. The connection check is deliberately performed on that looper.
 */
inline fun MediaController?.onControllerLooper(
    crossinline block: (MediaController) -> Unit
) {
    val active = this ?: return
    val looper = active.applicationLooper
    if (Looper.myLooper() == looper) {
        if (active.isConnected) runCatching { block(active) }
    } else {
        Handler(looper).post {
            if (active.isConnected) runCatching { block(active) }
        }
    }
}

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
        val looper = peer.applicationLooper
        val pauseAction = Runnable {
            if (!pausingPeer.compareAndSet(false, true)) return@Runnable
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

        if (Looper.myLooper() == looper) {
            pauseAction.run()
        } else {
            Handler(looper).post(pauseAction)
        }
    }
}
