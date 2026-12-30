package app.vidxtube.core.player.organ

import androidx.media3.session.MediaController

/** Coordinates focus between the two independent organ sessions. */
object PlaybackFocusManager {
    @Volatile private var vidxlyController: MediaController? = null
    @Volatile private var swarlyxController: MediaController? = null

    @Synchronized fun registerVidxly(controller: MediaController?) { vidxlyController = controller }
    @Synchronized fun registerSwarlyx(controller: MediaController?) { swarlyxController = controller }

    fun onVidxlyPlaybackStarting() {
        swarlyxController?.let { if (it.isPlaying || it.playWhenReady) it.pause() }
    }

    fun onSwarlyxPlaybackStarting() {
        vidxlyController?.let { if (it.isPlaying || it.playWhenReady) it.pause() }
    }
}
