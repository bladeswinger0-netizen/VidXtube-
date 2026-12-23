package app.vidxtube

import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.ComponentName
import android.content.Intent
import android.content.res.Configuration
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Rational
import android.view.View
import androidx.activity.ComponentActivity
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.media3.ui.PlayerView
import app.vidxtube.core.player.PlaybackCommands
import app.vidxtube.core.player.VidXtubePlaybackService
import com.google.common.util.concurrent.ListenableFuture

/**
 * Owns the actual video surface while in Android picture-in-picture.
 * Keeping this surface in a tiny dedicated activity avoids asking the main
 * Compose/LazyColumn hierarchy to resize and re-parent its video surface.
 */
@androidx.annotation.OptIn(markerClass = [UnstableApi::class])
class PipPlayerActivity : ComponentActivity() {
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var playerListener: Player.Listener? = null
    private lateinit var playerView: PlayerView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            finish()
            return
        }
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_pip_player)
        playerView = findViewById(R.id.pip_player_view)
        playerView.useController = false
        playerView.setOnClickListener {
            startActivity(
                Intent(this, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                }
            )
            finish()
        }

        val token = SessionToken(
            applicationContext,
            ComponentName(applicationContext, VidXtubePlaybackService::class.java)
        )
        val future = MediaController.Builder(applicationContext, token).buildAsync()
        controllerFuture = future
        future.addListener({
            if (isFinishing || isDestroyed) return@addListener
            val connected = runCatching { future.get() }.getOrNull() ?: run {
                finish()
                return@addListener
            }
            mediaController = connected
            playerView.player = connected
            val listener = object : Player.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && isInPictureInPictureMode) {
                        setPictureInPictureParams(buildPipParams(isPlaying))
                    }
                }
            }
            playerListener = listener
            connected.addListener(listener)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                enterPictureInPictureMode(buildPipParams(connected.isPlaying))
            }
        }, java.util.concurrent.Executor { command -> Handler(Looper.getMainLooper()).post(command) })
    }

    private fun buildPipParams(isPlaying: Boolean): PictureInPictureParams {
        val playPauseIntent = PendingIntent.getService(
            this,
            741,
            Intent(this, VidXtubePlaybackService::class.java)
                .setAction(PlaybackCommands.ACTION_PIP_PLAY_PAUSE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this,
            742,
            Intent(this, VidXtubePlaybackService::class.java)
                .setAction(PlaybackCommands.ACTION_PIP_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val actions = listOf(
            RemoteAction(
                Icon.createWithResource(
                    this,
                    if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
                ),
                if (isPlaying) "Pause" else "Play",
                "Toggle video playback",
                playPauseIntent
            ),
            RemoteAction(
                Icon.createWithResource(this, android.R.drawable.ic_menu_close_clear_cancel),
                "Stop",
                "Stop playback",
                stopIntent
            )
        )
        return PictureInPictureParams.Builder()
            .setAspectRatio(Rational(16, 9))
            .setActions(actions)
            .apply {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    setAutoEnterEnabled(false)
                    setSeamlessResizeEnabled(true)
                }
            }
            .build()
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        playerView.visibility = View.VISIBLE
    }

    override fun onDestroy() {
        playerListener?.let { mediaController?.removeListener(it) }
        playerListener = null
        playerViewOrNull()?.player = null
        mediaController = null
        controllerFuture?.let(MediaController::releaseFuture)
        controllerFuture = null
        super.onDestroy()
    }

    private fun playerViewOrNull(): PlayerView? =
        if (::playerView.isInitialized) playerView else null
}
