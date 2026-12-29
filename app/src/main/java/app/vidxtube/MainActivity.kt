
package app.vidxtube

import android.app.PictureInPictureParams
import android.app.PendingIntent
import android.app.RemoteAction
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.RenderEffect as PlatformRenderEffect
import android.graphics.BitmapFactory
import android.graphics.drawable.Icon
import android.os.Bundle
import android.content.ComponentName
import android.content.pm.ActivityInfo
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.widget.FrameLayout
import android.os.Build
import android.util.Rational
import android.util.LruCache
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Subscriptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalDensity
import app.vidxtube.core.database.OrganVaultFactory
import app.vidxtube.core.database.LegacyOrganVaultImporter
import app.vidxtube.core.database.LegacySharedDatabaseMigrator
import app.vidxtube.core.database.WatchHistoryEntity
import app.vidxtube.core.database.SavedVideoEntity
import app.vidxtube.core.database.FeedItemEntity
import app.vidxtube.core.database.QueueItemEntity
import app.vidxtube.core.database.PlaylistEntity
import app.vidxtube.core.database.PlaylistVideoEntity
import app.vidxtube.core.network.YouTubeRssRepository
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.media3.ui.PlayerView
import androidx.media3.ui.SubtitleView
import androidx.media3.ui.CaptionStyleCompat
import com.google.common.util.concurrent.ListenableFuture
import app.vidxtube.core.player.PlaybackCommands
import app.vidxtube.core.player.organ.MediaOrgan
import app.vidxtube.core.player.organ.OrganPlaybackCoordinator
import app.vidxtube.core.player.organ.OrganHandoffPolicy
import app.vidxtube.core.player.PlaybackCheckpointPolicy
import app.vidxtube.core.player.PlaybackDiagnostics
import app.vidxtube.core.player.CinemaGesturePolicy
import app.vidxtube.core.player.PlaybackDiagnosticEvent
import app.vidxtube.core.player.StreamRecoveryPolicy
import app.vidxtube.core.player.StreamErrorClassifier
import app.vidxtube.core.player.VidXtubePlaybackService
import app.vidxtube.core.community.CommunityApi
import app.vidxtube.core.community.SponsorCategories
import app.vidxtube.core.community.SponsorSegment
import app.vidxtube.core.community.ReturnDislikeStats
import app.vidxtube.core.community.DeArrowBranding
import app.vidxtube.core.extractor.InnerTubeXProvider
import app.vidxtube.core.extractor.NewPipeProvider
import app.vidxtube.core.extractor.VideoExtractionRepository
import app.vidxtube.core.extractor.YtDlpFallbackProvider
import app.vidxtube.core.extractor.YouTubeSearchRepository
import app.vidxtube.core.model.AudioTrack
import app.vidxtube.core.model.AudioRepeatMode
import app.vidxtube.core.model.AudioQueuePolicy
import app.vidxtube.core.model.ExperienceHandoffPolicy
import app.vidxtube.core.model.AudioStreamSelector
import app.vidxtube.core.model.AudioStreamHealthPolicy
import app.vidxtube.core.model.AudioTrackMatchPolicy
import app.vidxtube.core.extractor.CaptionTranscriptRepository
import app.vidxtube.core.model.ResolveOutcome
import app.vidxtube.core.model.CaptionTrack
import app.vidxtube.core.model.CaptionTrackSelector
import app.vidxtube.core.model.StreamChapter
import app.vidxtube.core.model.StoryboardPreview
import app.vidxtube.core.model.SabrPlaybackMetadata
import app.vidxtube.core.model.StreamVariant
import app.vidxtube.core.model.StreamVariantSelector
import app.vidxtube.core.model.ResumePositionPolicy
import app.vidxtube.core.model.AutoplayQueuePolicy
import app.vidxtube.core.model.Video
import app.vidxtube.core.model.SearchContinuation
import app.vidxtube.core.model.YouTubePlaylistPage
import app.vidxtube.core.model.YouTubePlaylistSummary
import app.vidxtube.core.model.YouTubeChannelSummary
import app.vidxtube.core.model.YouTubeChannelProfile
import app.vidxtube.core.model.YouTubeChannelTab
import app.vidxtube.core.model.YouTubeChannelTabPage
import app.vidxtube.feature.home.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.roundToInt


private fun restoredPlaybackHeaders(encoded: String?): Map<String, String> = runCatching {
    val json = org.json.JSONObject(encoded.orEmpty())
    buildMap {
        val keys = json.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val value = json.optString(key)
            if (key.isNotBlank() && value.isNotBlank() && key.length <= 128 && value.length <= 4096) {
                put(key, value)
            }
        }
    }
}.getOrDefault(emptyMap())

private fun restoredCaptionTracks(encoded: String?): List<CaptionTrack> = runCatching {
    val array = org.json.JSONArray(encoded.orEmpty())
    (0 until array.length()).mapNotNull { index ->
        val item = array.optJSONObject(index) ?: return@mapNotNull null
        val url = item.optString("url").takeIf { it.startsWith("https://") || it.startsWith("http://") }
            ?: return@mapNotNull null
        val mime = item.optString("mime")
        if (mime !in setOf("text/vtt", "application/x-subrip", "application/ttml+xml")) return@mapNotNull null
        CaptionTrack(
            url = url,
            mimeType = mime,
            languageTag = item.optString("language"),
            label = item.optString("label"),
            autoGenerated = item.optBoolean("auto")
        )
    }
}.getOrDefault(emptyList())


private fun encodeVideoSnapshot(videos: List<Video>): String {
    val array = org.json.JSONArray()
    videos.asSequence().distinctBy(Video::id).take(120).forEach { video ->
        array.put(org.json.JSONObject().apply {
            put("id", video.id); put("title", video.title); put("channelId", video.channelId)
            put("channelName", video.channelName); put("thumbnailUrl", video.thumbnailUrl)
            put("durationSeconds", video.durationSeconds); put("publishedAtEpochMs", video.publishedAtEpochMs)
            put("viewCount", video.viewCount); put("url", video.url)
        })
    }
    return array.toString()
}

private fun decodeVideoSnapshot(encoded: String?): List<Video> {
    if (encoded.isNullOrBlank()) return emptyList()
    return runCatching {
        val array = org.json.JSONArray(encoded)
        (0 until minOf(array.length(), 120)).mapNotNull { index ->
            val item = array.optJSONObject(index) ?: return@mapNotNull null
            val id = item.optString("id").takeIf { it.isNotBlank() && it.length <= 128 } ?: return@mapNotNull null
            val title = item.optString("title").takeIf { it.isNotBlank() } ?: "Video"
            val url = item.optString("url").takeIf { it.startsWith("https://") || it.startsWith("http://") }
                ?: "https://www.youtube.com/watch?v=$id"
            Video(
                id = id, title = title,
                channelId = item.optString("channelId").takeIf(String::isNotBlank),
                channelName = item.optString("channelName").takeIf(String::isNotBlank),
                thumbnailUrl = item.optString("thumbnailUrl").takeIf { it.startsWith("https://") || it.startsWith("http://") },
                durationSeconds = if (item.isNull("durationSeconds")) null else item.optLong("durationSeconds").takeIf { it >= 0L },
                publishedAtEpochMs = if (item.isNull("publishedAtEpochMs")) null else item.optLong("publishedAtEpochMs").takeIf { it > 0L },
                viewCount = if (item.isNull("viewCount")) null else item.optLong("viewCount").takeIf { it >= 0L },
                url = url
            )
        }.distinctBy(Video::id)
    }.getOrDefault(emptyList())
}

private fun formatCount(value: Number): String {
    val count = value.toLong().coerceAtLeast(0L)
    return when {
        count < 1_000L -> count.toString()
        count < 1_000_000L -> {
            val scaled = count / 1_000.0
            if (count < 10_000L) String.format(java.util.Locale.US, "%.1fK", scaled)
            else String.format(java.util.Locale.US, "%.0fK", scaled)
        }
        count < 1_000_000_000L -> {
            val scaled = count / 1_000_000.0
            if (count < 10_000_000L) String.format(java.util.Locale.US, "%.1fM", scaled)
            else String.format(java.util.Locale.US, "%.0fM", scaled)
        }
        else -> {
            val scaled = count / 1_000_000_000.0
            if (count < 10_000_000_000L) String.format(java.util.Locale.US, "%.1fB", scaled)
            else String.format(java.util.Locale.US, "%.0fB", scaled)
        }
    }
}

private fun formatDuration(value: Number): String {
    val totalSeconds = value.toLong().coerceAtLeast(0L)
    val hours = totalSeconds / 3_600L
    val minutes = (totalSeconds % 3_600L) / 60L
    val seconds = totalSeconds % 60L

    return if (hours > 0L) {
        String.format(java.util.Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(java.util.Locale.US, "%d:%02d", minutes, seconds)
    }
}

private enum class ExperienceMode { VIDEO, MUSIC }

private enum class Destination(val label: String) {
    HOME("Home"), EXPLORE("Explore"), SUBSCRIPTIONS("Subscriptions"), LIBRARY("Library")
}

@UnstableApi
private fun sponsorBlockLocalUserId(context: android.content.Context): String {
    val prefs = context.getSharedPreferences("vidxtube_sponsorblock", android.content.Context.MODE_PRIVATE)
    val existing = prefs.getString("local_user_id", null)
        ?.takeIf { it.matches(Regex("[A-Fa-f0-9-]{36}")) }
    if (existing != null) return existing
    return java.util.UUID.randomUUID().toString().also { generated ->
        prefs.edit().putString("local_user_id", generated).apply()
    }
}

@UnstableApi
class MainActivity : ComponentActivity() {
    private var playbackActive = false
    private var playbackIsPlaying = false
    private var pipModeCallback: ((Boolean) -> Unit)? = null
    private var closePlayerCallback: (() -> Unit)? = null
    private var playbackEndedCallback: (() -> Unit)? = null
    private var pendingEndedMediaId: String? = null
    private var lastEndedMediaId: String? = null
    private var pendingPipEntry = false
    private var pipEntryRetryCount = 0
    private var pipEntryRetry: Runnable? = null
    private var pipControllerFuture: ListenableFuture<MediaController>? = null
    private var pipController: MediaController? = null
    private var pipPlayerView: PlayerView? = null
    private var pipSurfaceCallback: android.view.SurfaceHolder.Callback? = null
    // Use the exact MediaController that owns the in-app PlayerView. A second
    // controller can clear the shared session's video output during the PiP handoff.
    private var pipSurfaceController: MediaController? = null
    private var originalCinemaWindowBrightness: Float? = null

    private val activityPlaybackListener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: androidx.media3.common.MediaItem?, reason: Int) {
            if (mediaItem != null) {
                lastEndedMediaId = null
                if (pendingEndedMediaId != mediaItem.mediaId) pendingEndedMediaId = null
            }
        }
        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState != Player.STATE_ENDED) return
            val mediaId = pipController?.currentMediaItem?.mediaId ?: return
            if (mediaId == lastEndedMediaId) return
            lastEndedMediaId = mediaId
            val callback = playbackEndedCallback
            if (callback == null) pendingEndedMediaId = mediaId else callback.invoke()
        }
    }

    private fun attachPictureInPictureSurface(active: MediaController): Boolean {
        val root = findViewById<FrameLayout>(android.R.id.content) ?: return false
        pipPlayerView?.let { existing ->
            if (existing.isAttachedToWindow) {
                val surfaceReady = (existing.videoSurfaceView as? android.view.SurfaceView)
                    ?.holder?.surface?.isValid == true
                return surfaceReady
            }
            existing.player = null
            (existing.parent as? FrameLayout)?.removeView(existing)
            pipPlayerView = null
        }
        if (active.currentMediaItem == null || active.playbackState == Player.STATE_IDLE) return false
        val view = (LayoutInflater.from(this).inflate(R.layout.player_view_pip, root, false) as PlayerView).apply {
            player = active
            useController = false
            setKeepContentOnPlayerReset(true)
            setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
            setShutterBackgroundColor(android.graphics.Color.BLACK)
            setResizeMode(androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT)
            // Keep Media3's SurfaceView synchronized with the Compose-hosted window
            // during PiP bounds changes; the PiP layout uses a real SurfaceView.
            setEnableComposeSurfaceSyncWorkaround(true)
        }
        root.addView(view, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        view.bringToFront()
        pipPlayerView = view
        // SurfaceView readiness is event-driven. Retry immediately when Android
        // creates the producer instead of relying only on a short polling window.
        val surfaceCallback = object : android.view.SurfaceHolder.Callback {
            override fun surfaceCreated(holder: android.view.SurfaceHolder) {
                runOnUiThread {
                    if (pipPlayerView !== view || isFinishing || isDestroyed || isInPictureInPictureMode) return@runOnUiThread
                    pipEntryRetry?.let { Handler(Looper.getMainLooper()).removeCallbacks(it) }
                    pipEntryRetry = null
                    enterPlayerPictureInPicture()
                }
            }
            override fun surfaceChanged(holder: android.view.SurfaceHolder, format: Int, width: Int, height: Int) = Unit
            override fun surfaceDestroyed(holder: android.view.SurfaceHolder) = Unit
        }
        pipSurfaceCallback = surfaceCallback
        (view.videoSurfaceView as? android.view.SurfaceView)?.holder?.addCallback(surfaceCallback)
        // Do not enter PiP merely because the PlayerView is attached. SurfaceView
        // creates its producer asynchronously; entering before its Surface is valid
        // can leave the PiP window audio-only until the Activity is reopened.
        val surfaceReady = (view.videoSurfaceView as? android.view.SurfaceView)
            ?.holder?.surface?.isValid == true
        return view.isAttachedToWindow && surfaceReady
    }

    private fun detachPictureInPictureSurface() {
        val view = pipPlayerView ?: return
        (view.videoSurfaceView as? android.view.SurfaceView)?.holder?.let { holder ->
            pipSurfaceCallback?.let(holder::removeCallback)
        }
        pipSurfaceCallback = null
        view.player = null
        (view.parent as? FrameLayout)?.removeView(view)
        pipPlayerView = null
    }

    private fun setPlayerFullscreen(enabled: Boolean) {
        requestedOrientation = if (enabled) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        WindowInsetsControllerCompat(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (enabled) hide(WindowInsetsCompat.Type.systemBars()) else show(WindowInsetsCompat.Type.systemBars())
        }
    }

    fun applyCinemaGestureBrightness(level: Float) {
        if (originalCinemaWindowBrightness == null) {
            originalCinemaWindowBrightness = window.attributes.screenBrightness
        }
        window.attributes = window.attributes.apply {
            screenBrightness = level.coerceIn(0.01f, 1f)
        }
    }

    private fun restoreCinemaGestureBrightness() {
        val original = originalCinemaWindowBrightness ?: return
        originalCinemaWindowBrightness = null
        window.attributes = window.attributes.apply { screenBrightness = original }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val token = SessionToken(applicationContext, ComponentName(applicationContext, VidXtubePlaybackService::class.java))
        pipControllerFuture = MediaController.Builder(applicationContext, token).buildAsync().also { future ->
            future.addListener({
                runCatching { pipController = future.get().also { it.addListener(activityPlaybackListener) } }
            }, java.util.concurrent.Executor { command -> Handler(Looper.getMainLooper()).post(command) })
        }
        setContent {
            var inPipMode by remember { mutableStateOf(false) }
            pipModeCallback = { inPipMode = it }
            VidXtubeApp(
                inPipMode = inPipMode,
                onPlaybackActiveChanged = { playbackActive = it },
                onPlaybackPlayingChanged = { playing ->
                    playbackIsPlaying = playing
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && isInPictureInPictureMode) {
                        setPictureInPictureParams(pictureInPictureParams())
                    }
                },
                onPopOut = ::enterPlayerPictureInPicture,
            onPipSurfaceControllerChanged = { pipSurfaceController = it },
                onClosePlayerChanged = { closePlayerCallback = it },
                onPlayerDismissed = ::restoreCinemaGestureBrightness,
                onPlaybackEndedChanged = { callback ->
                playbackEndedCallback = callback
                if (pendingEndedMediaId != null &&
                    pipController?.currentMediaItem?.mediaId == pendingEndedMediaId) {
                    pendingEndedMediaId = null
                    callback()
                } else pendingEndedMediaId = null
            },
                onFullscreenChanged = ::setPlayerFullscreen
            )
        }
    }

    @androidx.annotation.OptIn(markerClass = [UnstableApi::class])
    private fun pictureInPictureParams(): PictureInPictureParams {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || !playbackActive) {
            return PictureInPictureParams.Builder().build()
        }
        val toggleIntent = PendingIntent.getService(
            this, 41,
            android.content.Intent(this, VidXtubePlaybackService::class.java)
                .setAction(PlaybackCommands.ACTION_PIP_PLAY_PAUSE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this, 42,
            android.content.Intent(this, VidXtubePlaybackService::class.java)
                .setAction(PlaybackCommands.ACTION_PIP_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val toggleIcon = if (playbackIsPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
        val toggleLabel = if (playbackIsPlaying) "Pause" else "Play"
        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(Rational(16, 9))
            .setActions(listOf(
                RemoteAction(
                    Icon.createWithResource(this, toggleIcon),
                    toggleLabel, "Toggle video playback", toggleIntent
                ),
                RemoteAction(
                    Icon.createWithResource(this, android.R.drawable.ic_menu_close_clear_cancel),
                    "Stop", "Stop playback", stopIntent
                )
            ))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(false)
            builder.setSeamlessResizeEnabled(true)
        }
        return builder.build()
    }

    private fun schedulePictureInPictureRetry() {
        if (pipEntryRetry != null) return
        if (pipEntryRetryCount >= 12) {
            pipEntryRetryCount = 0
            return
        }
        pipEntryRetryCount++
        val retry = Runnable {
            pipEntryRetry = null
            enterPlayerPictureInPicture()
        }
        pipEntryRetry = retry
        Handler(Looper.getMainLooper()).postDelayed(retry, 150L)
    }

    private fun enterPlayerPictureInPicture() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || !playbackActive) {
            pipEntryRetryCount = 0
            return
        }
        if (isInPictureInPictureMode || isFinishing || isDestroyed) return
        if (pipController == null) {
            val future = pipControllerFuture ?: return
            if (!pendingPipEntry) {
                pendingPipEntry = true
                future.addListener({
                    pendingPipEntry = false
                    val connected = runCatching { future.get() }.getOrNull()
                    if (connected != null && pipController == null) {
                        pipController = connected
                        connected.addListener(activityPlaybackListener)
                    }
                    if (connected != null && !isFinishing && !isDestroyed && !isInPictureInPictureMode) {
                        enterPlayerPictureInPicture()
                    }
                }, java.util.concurrent.Executor { command -> Handler(Looper.getMainLooper()).post(command) })
            }
            return
        }
        // Capture a stable, non-null controller outside the async callback above.
        val activeController = pipSurfaceController ?: run {
            schedulePictureInPictureRetry()
            return
        }
        // Stream startup and MediaController delivery can race the user's PiP tap.
        // Retry briefly instead of silently dropping the PiP request or opening an empty window.
        if (activeController.currentMediaItem == null || activeController.playbackState == Player.STATE_IDLE) {
            schedulePictureInPictureRetry()
            return
        }
        if (!attachPictureInPictureSurface(activeController)) {
            schedulePictureInPictureRetry()
            return
        }
        pipEntryRetryCount = 0
        pipEntryRetry?.let { Handler(Looper.getMainLooper()).removeCallbacks(it) }
        pipEntryRetry = null
        if (!enterPictureInPictureMode(pictureInPictureParams())) detachPictureInPictureSurface()
    }

    override fun onDestroy() {
        pipEntryRetry?.let { Handler(Looper.getMainLooper()).removeCallbacks(it) }
        pipEntryRetry = null
        detachPictureInPictureSurface()
        restoreCinemaGestureBrightness()
        pipController?.removeListener(activityPlaybackListener)
        pipController = null
        pipSurfaceController = null
        pipControllerFuture?.let { MediaController.releaseFuture(it) }
        pipControllerFuture = null
        super.onDestroy()
    }

    override fun onStop() {
        // Backgrounding or a PiP transition must never kill the active media session.
        // Only an actual finishing activity dismisses playback; the PiP Stop action is explicit.
        if (isFinishing) {
            restoreCinemaGestureBrightness()
            if (playbackActive) closePlayerCallback?.invoke()
        }
        super.onStop()
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        if (!isInPictureInPictureMode) detachPictureInPictureSurface()
        pipModeCallback?.invoke(isInPictureInPictureMode)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@androidx.annotation.OptIn(markerClass = [UnstableApi::class])
@Composable
private fun VidXtubeApp(
    inPipMode: Boolean,
    onPlaybackActiveChanged: (Boolean) -> Unit,
    onPlaybackPlayingChanged: (Boolean) -> Unit,
    onPopOut: () -> Unit,
    onClosePlayerChanged: (() -> Unit) -> Unit,
    onPlayerDismissed: () -> Unit,
    onPlaybackEndedChanged: (() -> Unit) -> Unit,
    onFullscreenChanged: (Boolean) -> Unit,
    onPipSurfaceControllerChanged: (MediaController?) -> Unit
) {
    val context = LocalContext.current
    val uiState = remember(context) { context.getSharedPreferences("vidxsrot_ui_state", android.content.Context.MODE_PRIVATE) }
    val watchPageListState = rememberLazyListState(
        initialFirstVisibleItemIndex = uiState.getInt("watch_scroll_index", 0).coerceAtLeast(0),
        initialFirstVisibleItemScrollOffset = uiState.getInt("watch_scroll_offset", 0).coerceAtLeast(0)
    )
    var experienceMode by rememberSaveable {
        val savedMode = uiState.getString("experience_mode", null)
        val legacyMusicShell = uiState.getString("destination", null) == "SWARLYX"
        mutableStateOf(
            runCatching {
                ExperienceMode.valueOf(savedMode ?: if (legacyMusicShell) "MUSIC" else "VIDEO")
            }.getOrDefault(ExperienceMode.VIDEO)
        )
    }
    val shellStateHolder = rememberSaveableStateHolder()
    val organCoordinator = remember {
        OrganPlaybackCoordinator(if (experienceMode == ExperienceMode.MUSIC) MediaOrgan.SWARLYX else MediaOrgan.VIDXLY)
    }
    val organTransitionScope = rememberCoroutineScope()
    val hapticFeedback = LocalHapticFeedback.current
    var morphTrigger by remember { mutableIntStateOf(0) }
    var morphOrigin by remember { mutableStateOf(InfinityOrgan.VIDXLY) }
    var morphCenter by remember { mutableStateOf(Offset.Zero) }
    var morphRefractionActive by remember { mutableStateOf(false) }
    val morphRefractionShader = remember { createQuantumMorphRefractionShader() }
    var morphBusy by remember { mutableStateOf(false) }
    var handoffPausedPlayback by remember { mutableStateOf(false) }
    var destination by rememberSaveable {
        mutableStateOf(Destination.values().firstOrNull { it.name == uiState.getString("destination", null) } ?: Destination.HOME)
    }
    var searchOpen by rememberSaveable { mutableStateOf(uiState.getBoolean("search_open", false)) }
    var aboutOpen by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf(uiState.getString("last_search_query", "").orEmpty()) }
    var activeSearchQuery by rememberSaveable { mutableStateOf(uiState.getString("last_search_query", "").orEmpty()) }
    var restoredSearchQuery by remember { mutableStateOf("") }
    var results by remember { mutableStateOf(decodeVideoSnapshot(uiState.getString("watch_results", null))) }
    var playlistResults by remember { mutableStateOf<List<YouTubePlaylistSummary>>(emptyList()) }
    var channelResults by remember { mutableStateOf<List<YouTubeChannelSummary>>(emptyList()) }
    var channelSearchContinuation by remember { mutableStateOf<SearchContinuation?>(null) }
    var loadingMoreChannelSearch by remember { mutableStateOf(false) }
    var browsingChannel by remember { mutableStateOf<YouTubeChannelSummary?>(null) }
    var browsingChannelProfile by remember { mutableStateOf<YouTubeChannelProfile?>(null) }
    var browsingChannelTab by remember { mutableStateOf<YouTubeChannelTab?>(null) }
    var browsingChannelPlaylists by remember { mutableStateOf<List<YouTubePlaylistSummary>>(emptyList()) }
    var browsingChannelContinuation by remember { mutableStateOf<SearchContinuation?>(null) }
    var browsingChannelLoadingMore by remember { mutableStateOf(false) }
    var browsingChannelVideos by remember { mutableStateOf<List<Video>>(emptyList()) }
    var browsingChannelLoading by remember { mutableStateOf(false) }
    var browsingChannelError by remember { mutableStateOf<String?>(null) }
    var searchContinuation by remember { mutableStateOf<SearchContinuation?>(null) }
    var playlistSearchContinuation by remember { mutableStateOf<SearchContinuation?>(null) }
    var loadingMoreSearch by remember { mutableStateOf(false) }
    var loadingMorePlaylistSearch by remember { mutableStateOf(false) }
    var selectedPlaylist by remember { mutableStateOf<YouTubePlaylistSummary?>(null) }
    var playlistPage by remember { mutableStateOf<YouTubePlaylistPage?>(null) }
    var playlistLoading by remember { mutableStateOf(false) }
    var playlistLoadingMore by remember { mutableStateOf(false) }
    var playlistError by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var searchNotice by remember { mutableStateOf<String?>(null) }
    var hasSearched by rememberSaveable { mutableStateOf(uiState.getBoolean("has_searched", searchOpen && activeSearchQuery.isNotBlank())) }
    var selectedVideo by remember { mutableStateOf(decodeVideoSnapshot(uiState.getString("selected_video", null)).firstOrNull()) }
    var audioOnlyMode by rememberSaveable { mutableStateOf(uiState.getBoolean("audio_only_mode", false)) }
    var audioRepeatMode by rememberSaveable {
        mutableStateOf(runCatching {
            AudioRepeatMode.valueOf(uiState.getString("audio_repeat_mode", "OFF") ?: "OFF")
        }.getOrDefault(AudioRepeatMode.OFF))
    }
    var audioShuffleEnabled by rememberSaveable { mutableStateOf(uiState.getBoolean("audio_shuffle_enabled", false)) }
    var audioShuffleOrder by rememberSaveable {
        mutableStateOf(
            uiState.getString("audio_shuffle_order", "").orEmpty()
                .split(',')
                .mapNotNull(String::toIntOrNull)
        )
    }
    var attachToExistingSession by remember { mutableStateOf(false) }
    var playbackSessionChecked by remember { mutableStateOf(false) }
    var restoredPlaybackAttemptedId by remember { mutableStateOf<String?>(null) }
    var surfaceRebindVersion by remember { mutableIntStateOf(0) }
    var playerExpanded by remember { mutableStateOf(uiState.getBoolean("player_expanded", true)) }
    var autoPipOnMorph by rememberSaveable { mutableStateOf(uiState.getBoolean("auto_pip_on_morph", false)) }
    var miniPlayerOnLeft by remember { mutableStateOf(false) }
    var playerFullscreen by remember { mutableStateOf(false) }
    var resolving by remember { mutableStateOf(false) }
    var playbackError by remember { mutableStateOf<String?>(null) }
    var streamUrl by remember { mutableStateOf<String?>(null) }
    var sabrPlaybackMetadata by remember { mutableStateOf<SabrPlaybackMetadata?>(null) }
    var streamAudioUrl by remember { mutableStateOf<String?>(null) }
    var streamMimeType by remember { mutableStateOf<String?>(null) }
    var streamHeaders by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var streamAudioHeaders by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var captionTracks by remember { mutableStateOf<List<CaptionTrack>>(emptyList()) }
    var streamChapters by remember { mutableStateOf<List<StreamChapter>>(emptyList()) }
    var storyboardPreview by remember { mutableStateOf<StoryboardPreview?>(null) }
    var resumePositionMs by remember { mutableLongStateOf(0L) }
    var streamVariants by remember { mutableStateOf<List<StreamVariant>>(emptyList()) }
    var selectedStreamIndex by remember { mutableIntStateOf(0) }
    var playlistMenuExpanded by remember { mutableStateOf(false) }
    var channelVideos by remember { mutableStateOf<List<Video>>(emptyList()) }
    var relatedVideos by remember { mutableStateOf(decodeVideoSnapshot(uiState.getString("related_videos", null))) }
    var channelFeedLoading by remember { mutableStateOf(false) }
    var playQueue by remember { mutableStateOf<List<Video>>(emptyList()) }
    var autoplayItems by remember { mutableStateOf(decodeVideoSnapshot(uiState.getString("autoplay_items", null))) }
    var audioQueueItems by remember { mutableStateOf(emptyList<Video>()) }
    var autoplayIndex by remember { mutableIntStateOf(uiState.getInt("autoplay_index", -1)) }
    var autoplayListIsExplicit by remember { mutableStateOf(uiState.getBoolean("autoplay_explicit", false)) }
    var recommendationsOwnUpNext by remember { mutableStateOf(uiState.getBoolean("recommendations_own_up_next", false)) }
    var queueMessage by remember { mutableStateOf<String?>(null) }
    var queueLoaded by remember { mutableStateOf(false) }
    var storageReady by remember { mutableStateOf(false) }
    var queueExpanded by rememberSaveable { mutableStateOf(false) }
    var queueLoadAttempt by remember { mutableIntStateOf(0) }
    var queueLoadError by remember { mutableStateOf<String?>(null) }
    var queuePersistAttempt by remember { mutableIntStateOf(0) }
    var queueSaveError by remember { mutableStateOf<String?>(null) }
    var playbackRequest by remember { mutableIntStateOf(0) }
    // One in-memory next-track recipe only; expiring stream URLs are never persisted.
    var preResolvedAudio by remember { mutableStateOf<Pair<String, ResolveOutcome.Resolved>?>(null) }
    var currentPlaybackPositionMs by remember { mutableLongStateOf(0L) }
    var currentPlaybackPlayWhenReady by rememberSaveable { mutableStateOf(true) }
    var autoRefreshAttemptedVideoId by remember { mutableStateOf<String?>(null) }
    var autoRefreshAttemptCount by remember { mutableIntStateOf(0) }
    var subscriptionMessage by remember { mutableStateOf<String?>(null) }
    var deArrowTitle by remember { mutableStateOf<String?>(null) }
    var deArrowCandidates by remember { mutableStateOf<DeArrowBranding?>(null) }
    var deArrowTitleDraft by remember { mutableStateOf("") }
    var deArrowActionStatus by remember { mutableStateOf<String?>(null) }
    var sponsorSegments by remember { mutableStateOf<List<SponsorSegment>>(emptyList()) }
    var sponsorRefreshGeneration by remember { mutableLongStateOf(0L) }
    var sponsorVoteStatus by remember { mutableStateOf<String?>(null) }
    var returnDislikeStats by remember { mutableStateOf<ReturnDislikeStats?>(null) }
    var deArrowThumbnailUrl by remember { mutableStateOf<String?>(null) }
    var communityStatus by remember { mutableStateOf("Loading community enhancements…") }
    var transcriptLoading by remember { mutableStateOf(false) }
    var transcriptStatus by remember { mutableStateOf<String?>(null) }
    var savedVideoMessage by remember { mutableStateOf<String?>(null) }
    var playlistActionMessage by remember { mutableStateOf<String?>(null) }

    val autoplayEnabled by PlaybackPreferences.autoplayEnabled(context).collectAsState(initial = true)
    val sponsorBlockEnabled by PlaybackPreferences.sponsorBlockEnabled(context).collectAsState(initial = true)
    val sponsorCategories by PlaybackPreferences.sponsorCategories(context).collectAsState(initial = SponsorCategories.defaults)
    val preferredStreamHeight by PlaybackPreferences.preferredVideoHeight(context).collectAsState(initial = null)
    // Open isolated organ stores while the legacy database remains available for staged migration.
    val organVaults = remember(context) { OrganVaultFactory.open(context) }

    val vidxlyDao = remember(organVaults) { organVaults.vidxly }
    val searchRepository = remember { YouTubeSearchRepository() }
    val channelFeedRepository = remember { YouTubeRssRepository() }
    val communityApi = remember { CommunityApi() }
    val transcriptRepository = remember { CaptionTranscriptRepository() }
    val playlists by vidxlyDao.observePlaylists().collectAsState(initial = emptyList())
    val savedVideos by vidxlyDao.observeSavedVideos().collectAsState(initial = emptyList())
    val savedVideoIds = remember(savedVideos) { savedVideos.map { it.videoId }.toSet() }
    LaunchedEffect(organVaults) {
        val organImport = runCatching {
            LegacyOrganVaultImporter.migrateExisting(context, organVaults)
        }.onFailure { failure ->
            android.util.Log.e("SrotInfinity", "Legacy organ migration deferred; original files are preserved", failure)
        }
        val sharedImport = runCatching {
            LegacySharedDatabaseMigrator.migrate(context, organVaults)
        }.onFailure { failure ->
            android.util.Log.e("SrotInfinity", "Shared legacy migration deferred; source data has been preserved for recovery", failure)
        }
        storageReady = organImport.isSuccess && sharedImport.isSuccess
        if (storageReady) {
            audioQueueItems = organVaults.swarlyx.getAudioQueue().map { track ->
                Video(
                    id = track.videoId, title = track.title, channelId = track.artistId,
                    channelName = track.artistName, thumbnailUrl = track.artworkUrl,
                    durationSeconds = track.durationMs?.div(1_000L), url = track.watchUrl
                )
            }
        } else {
            queueLoadError = "Library migration needs recovery; saved queues are protected from overwrite."
        }
    }
    val subscriptions by vidxlyDao.observeSubscriptions().collectAsState(initial = emptyList())
    val subscribedChannelIds = remember(subscriptions) { subscriptions.map { it.channelId }.toSet() }
    // Only register providers that are genuinely implemented. A placeholder
    // fallback must never overwrite the useful primary-provider failure.
    val extractionRepository = remember(context) {
        VideoExtractionRepository(
            primary = NewPipeProvider(),
            fallback = YtDlpFallbackProvider(context.applicationContext),
            tertiary = InnerTubeXProvider(context.applicationContext)
        )
    }
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current

    LaunchedEffect(searchOpen) {
        uiState.edit().putBoolean("search_open", searchOpen).apply()
        if (searchOpen && activeSearchQuery.isNotBlank()) hasSearched = true
    }
    LaunchedEffect(
        experienceMode, destination, searchOpen, query, activeSearchQuery, hasSearched, results, audioOnlyMode,
        audioRepeatMode, audioShuffleEnabled, audioShuffleOrder,
        selectedVideo, relatedVideos, autoplayItems, autoplayIndex,
        autoplayListIsExplicit, recommendationsOwnUpNext, playerExpanded,
        watchPageListState.firstVisibleItemIndex, watchPageListState.firstVisibleItemScrollOffset
    ) {
        uiState.edit()
            .putString("experience_mode", experienceMode.name)
            .putString("destination", destination.name)
            .putBoolean("search_open", searchOpen)
            .putString("last_search_query", activeSearchQuery)
            .putString("query_text", query)
            .putBoolean("has_searched", hasSearched)
            .putString("watch_results", encodeVideoSnapshot(results))
            .putString("selected_video", encodeVideoSnapshot(listOfNotNull(selectedVideo)))
            .putString("related_videos", encodeVideoSnapshot(relatedVideos))
            .putString("autoplay_items", encodeVideoSnapshot(autoplayItems))
            .putInt("autoplay_index", autoplayIndex)
            .putBoolean("autoplay_explicit", autoplayListIsExplicit)
            .putBoolean("recommendations_own_up_next", recommendationsOwnUpNext)
            .putBoolean("audio_only_mode", audioOnlyMode)
            .putString("audio_repeat_mode", audioRepeatMode.name)
            .putBoolean("audio_shuffle_enabled", audioShuffleEnabled)
            .putString("audio_shuffle_order", audioShuffleOrder.joinToString(","))
            .putBoolean("player_expanded", playerExpanded)
            .putInt("watch_scroll_index", watchPageListState.firstVisibleItemIndex)
            .putInt("watch_scroll_offset", watchPageListState.firstVisibleItemScrollOffset)
            .apply()
    }
    SideEffect {
        onPlaybackActiveChanged(selectedVideo != null && streamUrl != null)
    }
    LaunchedEffect(inPipMode) {
        if (inPipMode && playerFullscreen) {
            playerFullscreen = false
            onFullscreenChanged(false)
        } else if (!inPipMode && selectedVideo != null && streamUrl != null) {
            attachToExistingSession = true
            surfaceRebindVersion += 1
        }
    }
    DisposableEffect(context) {
        val token = SessionToken(
            context.applicationContext,
            ComponentName(context.applicationContext, VidXtubePlaybackService::class.java)
        )
        val future = MediaController.Builder(context.applicationContext, token).buildAsync()
        future.addListener({
            try {
                val existing = future.get()
                val item = existing.currentMediaItem
                val uri = item?.localConfiguration?.uri?.toString()
                val mediaId = item?.mediaId
                if (!uri.isNullOrBlank() && !mediaId.isNullOrBlank() && streamUrl == null) {
                    val metadata = item.mediaMetadata
                    val title = metadata.title?.toString()?.takeIf { it.isNotBlank() } ?: "Video"
                    val channel = metadata.artist?.toString()?.takeIf { it.isNotBlank() }
                    val artwork = metadata.artworkUri?.toString()
                    val extras = metadata.extras
                    val previous = selectedVideo?.takeIf { it.id == mediaId }
                    val restored = Video(
                        mediaId, title, previous?.channelId, channel ?: previous?.channelName,
                        artwork ?: previous?.thumbnailUrl, previous?.durationSeconds,
                        url = "https://www.youtube.com/watch?v=$mediaId"
                    )
                    selectedVideo = restored
                    if (autoplayItems.none { it.id == mediaId }) {
                        autoplayItems = listOf(restored)
                        autoplayIndex = 0
                        autoplayListIsExplicit = false
                    } else autoplayIndex = autoplayItems.indexOfFirst { it.id == mediaId }
                    // Restore the experience from the service-owned MediaItem recipe.
                    // Preferences may be stale if the Activity was killed during a mode switch.
                    audioOnlyMode = extras?.getBoolean(
                        PlaybackCommands.EXTRA_AUDIO_ONLY, audioOnlyMode
                    ) ?: audioOnlyMode
                    streamUrl = uri
                    streamMimeType = extras?.getString(PlaybackCommands.EXTRA_VIDEO_MIME_TYPE)
                    streamAudioUrl = extras?.getString(PlaybackCommands.EXTRA_AUDIO_URI)
                        ?.takeIf { it.startsWith("https://") || it.startsWith("http://") }
                    streamHeaders = restoredPlaybackHeaders(extras?.getString(PlaybackCommands.EXTRA_VIDEO_HEADERS))
                    streamAudioHeaders = restoredPlaybackHeaders(extras?.getString(PlaybackCommands.EXTRA_AUDIO_HEADERS))
                    captionTracks = restoredCaptionTracks(extras?.getString(PlaybackCommands.EXTRA_CAPTIONS))
                    resumePositionMs = existing.currentPosition.coerceAtLeast(0L)
                    currentPlaybackPositionMs = resumePositionMs
                    attachToExistingSession = true
                }
            } catch (_: Exception) {
                // Keep the saved page snapshot; a fresh YouTube extraction can rebuild an expired session.
            } finally {
                playbackSessionChecked = true
            }
        }, java.util.concurrent.Executor { command ->
            Handler(Looper.getMainLooper()).post(command)
        })
        onDispose { MediaController.releaseFuture(future) }
    }

    LaunchedEffect(organVaults, queueLoadAttempt, storageReady) {
        if (!storageReady) return@LaunchedEffect
        queueLoadError = null
        try {
            val stored = vidxlyDao.getPlaybackQueue()
            playQueue = stored.map { item ->
                Video(item.videoId, item.title, item.channelId, item.channelName, item.thumbnailUrl,
                    item.durationSeconds, url = item.videoUrl)
            }
            queueLoaded = true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (exception: Exception) {
            // Never treat a failed read as an empty queue: that would overwrite
            // the recoverable database contents during the first persistence pass.
            queueLoadError = exception.localizedMessage
                ?.takeIf { it.isNotBlank() }
                ?: "The saved queue could not be restored."
        }
    }
    LaunchedEffect(playQueue, queueLoaded, queuePersistAttempt, storageReady) {
        if (storageReady && queueLoaded) {
            try {
                vidxlyDao.replacePlaybackQueue(playQueue.mapIndexed { index, item ->
                    QueueItemEntity(item.id, item.title, item.channelId, item.channelName,
                        item.thumbnailUrl, item.durationSeconds, item.url, index)
                })
                queueSaveError = null
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (exception: Exception) {
                queueSaveError = exception.localizedMessage
                    ?.takeIf { it.isNotBlank() }
                    ?: "Queue changes could not be saved."
            }
        }
    }

    // Playback belongs to the shared app coordinator, not to a particular UI surface.
    // Swarlyx intentionally does not compose the video PlayerSurface, so starting media
    // from that surface silently prevented every music selection from reaching Media3.
    LaunchedEffect(
        streamUrl, streamAudioUrl, streamMimeType, sabrPlaybackMetadata, selectedVideo?.id, resumePositionMs,
        streamHeaders, streamAudioHeaders, captionTracks, audioOnlyMode, attachToExistingSession
    ) {
        val media = selectedVideo
        val uri = streamUrl
        if (media != null && uri != null && !attachToExistingSession) {
            PlaybackCommands.play(
                context.applicationContext,
                uri,
                media.title,
                media.id,
                streamAudioUrl,
                resumePositionMs,
                streamHeaders,
                streamAudioHeaders,
                captionTracks,
                media.channelName,
                media.thumbnailUrl,
                streamMimeType,
                audioOnlyMode,
                currentPlaybackPlayWhenReady,
                sourceUrl = media.url,
                preferredHeight = streamVariants.getOrNull(selectedStreamIndex)?.height,
                audioMimeType = streamVariants.getOrNull(selectedStreamIndex)?.audioMimeType,
                preferredBitrate = streamVariants.getOrNull(selectedStreamIndex)?.bitrate,
                sabrMetadata = sabrPlaybackMetadata
            )
        }
    }

    fun closePlayer() {
        // Invalidate any in-flight extraction so a late result cannot reopen playback.
        playbackRequest += 1
        sponsorRefreshGeneration += 1L
        PlaybackCommands.stopAndDismiss(context)
        onPlayerDismissed()
        selectedVideo = null
        attachToExistingSession = false
        playerExpanded = true
        queueMessage = null
        streamUrl = null
        sabrPlaybackMetadata = null
        streamAudioUrl = null
        streamMimeType = null
        streamHeaders = emptyMap()
        streamAudioHeaders = emptyMap()
        captionTracks = emptyList()
        streamChapters = emptyList()
        storyboardPreview = null
        resumePositionMs = 0L
        currentPlaybackPositionMs = 0L
        resolving = false
        playbackError = null
    }

    SideEffect { onClosePlayerChanged(::closePlayer) }

    fun openVideo(
        video: Video,
        requestedResumePositionMs: Long? = null,
        isAutomaticRefresh: Boolean = false,
        autoplayItemsForVideo: List<Video>? = null,
        isAutoplayTransition: Boolean = false,
        audioOnlyRequested: Boolean = false,
        updateAutoplayContext: Boolean = true,
        playWhenReady: Boolean = true,
        audioFailureHistory: Set<String> = emptySet()
    ) {
        fun skipUnavailableAutoplayItem(message: String) {
            if (!isAutoplayTransition) {
                playbackError = message
                return
            }
            if (audioOnlyRequested) {
                val failedIndex = audioQueueItems.indexOfFirst { it.id == video.id }
                val attemptedIndices = audioQueueItems.mapIndexedNotNull { index, track ->
                    index.takeIf { track.id in audioFailureHistory }
                }.toSet()
                val followingIndex = AudioQueuePolicy.nextAfterFailure(
                    queueSize = audioQueueItems.size,
                    failedIndex = failedIndex,
                    repeatMode = audioRepeatMode,
                    shuffleOrder = audioShuffleOrder.takeIf { audioShuffleEnabled },
                    attemptedIndices = attemptedIndices
                )
                val following = followingIndex?.let(audioQueueItems::getOrNull)
                if (following != null) {
                    queueMessage = "Skipping an unavailable audio track."
                    openVideo(
                        following,
                        isAutoplayTransition = true,
                        audioOnlyRequested = true,
                        updateAutoplayContext = false,
                        audioFailureHistory = audioFailureHistory + video.id
                    )
                } else playbackError = message
                return
            }
            val failedIndex = autoplayItems.indexOfFirst { it.id == video.id }
            val following = if (failedIndex >= 0) autoplayItems.getOrNull(failedIndex + 1) else null
            if (following != null) {
                queueMessage = "Skipping an unavailable video and continuing."
                openVideo(
                    following,
                    autoplayItemsForVideo = autoplayItems,
                    isAutoplayTransition = true,
                    audioOnlyRequested = false
                )
            } else {
                val queued = playQueue.firstOrNull()
                if (queued != null) {
                    playQueue = playQueue.drop(1)
                    queueMessage = "Continuing with the next queued video."
                    openVideo(queued, isAutoplayTransition = true)
                } else playbackError = message
            }
        }
        if (!isAutomaticRefresh) audioOnlyMode = audioOnlyRequested
        if (!isAutomaticRefresh) currentPlaybackPlayWhenReady = playWhenReady
        // A personality switch must not overwrite the other experience's
        // Up Next context. Swarlyx owns audioQueueItems independently.
        if (updateAutoplayContext) {
            if (autoplayItemsForVideo != null) {
                autoplayListIsExplicit = true
                autoplayItems = autoplayItemsForVideo.distinctBy(Video::id)
                autoplayIndex = autoplayItems.indexOfFirst { it.id == video.id }
            } else if (!isAutomaticRefresh) {
                autoplayListIsExplicit = false
                autoplayItems = emptyList()
                autoplayIndex = -1
            }
        }
        if (updateAutoplayContext && !isAutomaticRefresh) {
            recommendationsOwnUpNext = false
        }
        if (!isAutomaticRefresh) {
            autoRefreshAttemptedVideoId = null
            autoRefreshAttemptCount = 0
        }
        playbackRequest += 1
        val requestId = playbackRequest
        sponsorRefreshGeneration += 1L
        val sponsorRequestId = sponsorRefreshGeneration
        val prefetchedAudio = preResolvedAudio?.takeIf { audioOnlyRequested && it.first == video.id }
        preResolvedAudio = null
        selectedVideo = video
        transcriptStatus = null
        transcriptLoading = false
        attachToExistingSession = false
        deArrowTitle = null
        deArrowCandidates = null
        deArrowTitleDraft = video.title
        deArrowActionStatus = null
        sponsorSegments = emptyList()
        sponsorVoteStatus = null
        returnDislikeStats = null
        deArrowThumbnailUrl = null
        communityStatus = "Loading community enhancements…"
        PlaybackCommands.updateSponsorSegments(context.applicationContext, emptyList())
        resumePositionMs = requestedResumePositionMs?.coerceAtLeast(0L) ?: 0L
        currentPlaybackPositionMs = resumePositionMs
        subscriptionMessage = null
        playerExpanded = true
        scope.launch {
            val sponsorResult = if (sponsorBlockEnabled) communityApi.sponsorSegments(video.id, sponsorCategories)
                else Result.success(emptyList())
            sponsorResult.onSuccess { segments ->
                if (requestId == playbackRequest && sponsorRequestId == sponsorRefreshGeneration) {
                    sponsorSegments = segments
                    PlaybackCommands.updateSponsorSegments(
                        context.applicationContext,
                        segments.map { it.startSeconds to it.endSeconds }
                    )
                }
            }
            val brandingResult = communityApi.deArrowBranding(video.id)
            if (requestId == playbackRequest) brandingResult.onSuccess { branding ->
                deArrowCandidates = branding
                deArrowTitle = branding?.title
                deArrowThumbnailUrl = branding?.thumbnailTimestampSeconds?.let {
                    communityApi.deArrowThumbnailUrl(video.id, it)
                }
            }
            val dislikeResult = communityApi.returnDislikeStats(video.id)
            if (requestId == playbackRequest) {
                dislikeResult.onSuccess { returnDislikeStats = it }
                communityStatus = if (sponsorResult.isSuccess || brandingResult.isSuccess || dislikeResult.isSuccess) {
                    "Community enhancements checked"
                } else "Community services unavailable; playback continues normally"
            }
        }
        channelVideos = emptyList()
        relatedVideos = emptyList()
        channelFeedLoading = video.channelId != null
        video.channelId?.let { channelId ->
            scope.launch {
                val result = channelFeedRepository.latestForChannel(channelId)
                result.onSuccess { videos ->
                    channelVideos = videos.filterNot { it.id == video.id }.take(12)
                    runCatching {
                        vidxlyDao.cacheFeed(videos.map { item ->
                            FeedItemEntity(item.id, channelId, item.title, item.thumbnailUrl,
                                item.publishedAtEpochMs, item.url)
                        })
                    }
                }
                channelFeedLoading = false
            }
        }
        streamUrl = null
        streamAudioUrl = null
        streamHeaders = emptyMap()
        streamAudioHeaders = emptyMap()
        captionTracks = emptyList()
        streamChapters = emptyList()
        storyboardPreview = null
        streamVariants = emptyList()
        selectedStreamIndex = 0
        playbackError = null
        resolving = true
        scope.launch {
            try {
                val previous = runCatching { vidxlyDao.getHistoryItem(video.id) }.getOrNull()
                if (requestId == playbackRequest) {
                    resumePositionMs = requestedResumePositionMs?.coerceAtLeast(0L)
                        ?: ResumePositionPolicy.fromHistory(
                            previous?.resumePositionMs ?: 0L,
                            previous?.durationMs ?: video.durationSeconds?.takeIf { it > 0L }?.times(1000L)
                        )
                    runCatching {
                        vidxlyDao.recordHistory(WatchHistoryEntity(
                            videoId = video.id, title = video.title, channelName = video.channelName,
                            thumbnailUrl = video.thumbnailUrl, resumePositionMs = resumePositionMs,
                            durationMs = video.durationSeconds?.takeIf { it >= 0L }?.times(1000L),
                            watchedAt = System.currentTimeMillis()
                        ))
                    }
                }
                val outcome = prefetchedAudio?.second ?: if (audioOnlyMode) {
                    extractionRepository.resolveAudioOnly(video.url)
                } else {
                    extractionRepository.resolve(video.url)
                }
                when (outcome) {
                    is ResolveOutcome.Resolved -> {
                        if (requestId == playbackRequest && audioOnlyMode) {
                            val match = AudioTrackMatchPolicy.evaluate(video, outcome.video)
                            if (!match.accepted) {
                                skipUnavailableAutoplayItem(
                                    match.reason ?: "The resolved recording did not match the selected Swarlyx track."
                                )
                                return@launch
                            }
                        }
                        if (requestId == playbackRequest) {
                            selectedVideo = outcome.video
                            relatedVideos = outcome.relatedVideos
                                .asSequence()
                                .filterNot { it.id == video.id }
                                .distinctBy(Video::id)
                                .take(24)
                                .toList()
                            // Preserve an explicitly supplied search, playlist, channel,
                            // or home-feed order. Only direct opens use the recommendation
                            // rail as their default Up Next source.
                            if (!autoplayListIsExplicit) {
                                autoplayItems = (listOf(outcome.video) + relatedVideos).distinctBy(Video::id)
                                autoplayIndex = 0
                                recommendationsOwnUpNext = true
                            } else {
                                autoplayIndex = autoplayItems.indexOfFirst { it.id == outcome.video.id }
                                recommendationsOwnUpNext = false
                            }
                            captionTracks = outcome.captions
                            streamChapters = outcome.chapters
                            storyboardPreview = outcome.storyboard
                            sabrPlaybackMetadata = outcome.sabr
                            streamVariants = if (audioOnlyMode) {
                                AudioStreamHealthPolicy.filterPlayableAudio(outcome.streams)
                            } else {
                                outcome.streams.filter { it.url.isNotBlank() && !it.isAudioOnly }
                            }
                            selectedStreamIndex = if (audioOnlyMode) {
                                AudioStreamSelector.bestIndex(streamVariants)
                            } else StreamVariantSelector.selectIndex(streamVariants, preferredStreamHeight)
                            val selectedStream = streamVariants.getOrNull(selectedStreamIndex)
                            val playable = selectedStream?.url
                            streamUrl = playable
                            streamMimeType = selectedStream?.mimeType
                            streamAudioUrl = selectedStream?.audioUrl
                            streamHeaders = selectedStream?.httpHeaders.orEmpty()
                            streamAudioHeaders = selectedStream?.audioHeaders.orEmpty()
                            if (playable == null) {
                                skipUnavailableAutoplayItem(if (audioOnlyMode) "No genuine audio-only stream was returned for this track." else "The extractor returned no playable video stream.")
                            }
                        }
                    }
                    is ResolveOutcome.Failed -> {
                        if (requestId == playbackRequest) skipUnavailableAutoplayItem(outcome.message)
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (exception: Exception) {
                if (requestId == playbackRequest) {
                    skipUnavailableAutoplayItem(
                        exception.localizedMessage?.takeIf { it.isNotBlank() }
                            ?: "Video extraction failed unexpectedly."
                    )
                }
            } finally {
                if (requestId == playbackRequest) resolving = false
            }
        }
    }

    LaunchedEffect(playbackSessionChecked, selectedVideo?.id, streamUrl, resolving) {
        val restored = selectedVideo
        if (playbackSessionChecked && restored != null && streamUrl == null &&
            !resolving && restoredPlaybackAttemptedId != restored.id) {
            restoredPlaybackAttemptedId = restored.id
            val wasExpanded = playerExpanded
            val savedOrder = autoplayItems
            val preserveExplicitOrder = autoplayListIsExplicit
            val checkpoint = context.getSharedPreferences(
                "vidxsrot_playback_checkpoint", android.content.Context.MODE_PRIVATE
            )
            val checkpointMatches = checkpoint.getString("media_id", null) == restored.id
            val restorePosition = if (checkpointMatches) {
                PlaybackCheckpointPolicy.positionMs(checkpoint.getLong("position_ms", 0L))
            } else null
            val restoreAudioOnly = if (checkpointMatches) {
                checkpoint.getBoolean(PlaybackCommands.EXTRA_AUDIO_ONLY, audioOnlyMode)
            } else audioOnlyMode
            val restorePlayIntent = if (checkpointMatches) {
                checkpoint.getBoolean("was_playing", true)
            } else currentPlaybackPlayWhenReady
            openVideo(
                restored,
                requestedResumePositionMs = restorePosition,
                autoplayItemsForVideo = if (preserveExplicitOrder) savedOrder else null,
                audioOnlyRequested = restoreAudioOnly,
                playWhenReady = restorePlayIntent
            )
            playerExpanded = wasExpanded
        }
    }

    // Resolve and install exactly one validated successor in the service-owned
    // Media3 playlist. Stream URLs and request headers remain transient in memory.
    LaunchedEffect(
        audioOnlyMode, selectedVideo?.id, streamUrl, resolving, audioQueueItems,
        audioRepeatMode, audioShuffleEnabled, audioShuffleOrder, currentPlaybackPlayWhenReady
    ) {
        val current = selectedVideo
        if (!audioOnlyMode || current == null || streamUrl.isNullOrBlank() ||
            resolving || !currentPlaybackPlayWhenReady) {
            preResolvedAudio = null
            PlaybackCommands.clearAudioSuccessor(context.applicationContext)
            return@LaunchedEffect
        }
        val currentIndex = audioQueueItems.indexOfFirst { it.id == current.id }
        val nextIndex = AudioQueuePolicy.nextIndex(
            queueSize = audioQueueItems.size,
            currentIndex = currentIndex,
            repeatMode = audioRepeatMode,
            shuffleOrder = audioShuffleOrder.takeIf { audioShuffleEnabled }
        )
        val nextTrack = nextIndex?.let(audioQueueItems::getOrNull)
            ?.takeIf { it.id != current.id }
        if (nextTrack == null) {
            preResolvedAudio = null
            PlaybackCommands.clearAudioSuccessor(context.applicationContext)
            return@LaunchedEffect
        }
        if (preResolvedAudio?.first == nextTrack.id) return@LaunchedEffect
        preResolvedAudio = null
        // Invalidate the old successor before resolving a changed queue context.
        PlaybackCommands.clearAudioSuccessor(context.applicationContext)
        try {
            val outcome = withTimeout(15_000L) {
                extractionRepository.resolveAudioOnly(nextTrack.url)
            }
            val resolved = outcome as? ResolveOutcome.Resolved ?: return@LaunchedEffect
            if (!AudioTrackMatchPolicy.evaluate(nextTrack, resolved.video).accepted) return@LaunchedEffect
            val candidates = AudioStreamHealthPolicy.filterPlayableAudio(resolved.streams)
            val stream = candidates.getOrNull(AudioStreamSelector.bestIndex(candidates))
                ?: return@LaunchedEffect
            val latestIndex = audioQueueItems.indexOfFirst { it.id == current.id }
            val latestNext = AudioQueuePolicy.nextIndex(
                queueSize = audioQueueItems.size,
                currentIndex = latestIndex,
                repeatMode = audioRepeatMode,
                shuffleOrder = audioShuffleOrder.takeIf { audioShuffleEnabled }
            )?.let(audioQueueItems::getOrNull)
            if (audioOnlyMode && selectedVideo?.id == current.id && latestNext?.id == nextTrack.id) {
                preResolvedAudio = nextTrack.id to resolved
                PlaybackCommands.setAudioSuccessor(
                    context = context.applicationContext,
                    mediaId = nextTrack.id,
                    uri = stream.url,
                    title = resolved.video.title,
                    artist = resolved.video.channelName,
                    artworkUri = resolved.video.thumbnailUrl,
                    mimeType = stream.mimeType,
                    headers = stream.httpHeaders
                )
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // If pre-resolution fails, the normal end-of-item resolver remains the fallback.
        }
    }

    fun enqueueVideo(video: Video) {
        if (!queueLoaded) {
            queueMessage = "Wait for the saved queue to finish restoring before changing it."
            return
        }
        if (selectedVideo?.id == video.id || playQueue.any { it.id == video.id }) {
            queueMessage = "That video is already playing or queued."
        } else if (playQueue.size >= 50) {
            queueMessage = "Queue limit reached (50 videos)."
        } else {
            playQueue = playQueue + video
            queueMessage = "Added to queue."
        }
    }

    fun playQueuedAt(index: Int, isAutoplayTransition: Boolean = false) {
        if (!queueLoaded) return
        val next = playQueue.getOrNull(index) ?: return
        playQueue = playQueue.filterIndexed { itemIndex, _ -> itemIndex != index }
        openVideo(next, isAutoplayTransition = isAutoplayTransition)
    }

    fun moveQueuedToNext(index: Int) {
        if (!queueLoaded || index !in playQueue.indices || index == 0) return
        playQueue = playQueue.toMutableList().apply {
            val selected = removeAt(index)
            add(0, selected)
        }
        queueMessage = "Moved to the front of the queue."
    }

    fun playNext(isAutoplayTransition: Boolean = false) = playQueuedAt(0, isAutoplayTransition)

    fun playFromList(video: Video, items: List<Video>) {
        openVideo(video, autoplayItemsForVideo = items)
    }

    // PiP now owns an Activity-root surface, so the watch list does not need to
    // jump to the top. Preserve the user's exact scroll position on return.
    val enterPictureInPictureSafely: () -> Unit = {
        scope.launch {
            withFrameNanos { }
            onPopOut()
        }
    }

    fun handleVideoEnded() {
        // Swarlyx owns its own repeat/shuffle queue. The VidxLY video-autoplay
        // preference must never disable audio repeat-one/repeat-all or audio queue advance.
        if (!audioOnlyMode && !autoplayEnabled) return
        val currentVideoId = selectedVideo?.id ?: return
        // Resolve against the current video ID as well as the cached index:
        // queue/list refreshes can invalidate an index without changing playback.
        if (audioOnlyMode) {
            val currentIndex = audioQueueItems.indexOfFirst { it.id == currentVideoId }
            val nextIndex = AudioQueuePolicy.nextIndex(
                queueSize = audioQueueItems.size,
                currentIndex = currentIndex,
                repeatMode = audioRepeatMode,
                shuffleOrder = audioShuffleOrder.takeIf { audioShuffleEnabled }
            )
            val nextAudioTrack = nextIndex?.let(audioQueueItems::getOrNull)
            if (nextAudioTrack != null) {
                openVideo(
                    nextAudioTrack,
                    isAutoplayTransition = true,
                    audioOnlyRequested = true,
                    updateAutoplayContext = false
                )
            }
            // Audio queue exhaustion is terminal for this audio session. Never
            // fall through into VidxLY recommendations or the video search queue.
            return
        } else {
            val nextFromList = AutoplayQueuePolicy.nextVideo(autoplayItems, currentVideoId, autoplayIndex)
            if (nextFromList != null) {
                openVideo(
                    nextFromList,
                    autoplayItemsForVideo = autoplayItems,
                    isAutoplayTransition = true,
                    audioOnlyRequested = false
                )
                return
            }
        }
        // The recommendation rail is the Up Next source after a direct video
        // open or when the user chooses a recommendation. Never switch sources
        // to unrelated search results just because that rail is exhausted.
        if (recommendationsOwnUpNext) {
            if (playQueue.isNotEmpty()) playNext(isAutoplayTransition = true)
            return
        }

        // Search and playlist continuations can contain duplicate-only pages.
        // Walk a bounded number of pages until a genuinely new item is found,
        // while preserving the original order and avoiding stale async handoffs.
        val requestAtEnd = playbackRequest
        if (selectedPlaylist != null &&
            playlistPage?.videos?.any { it.id == currentVideoId } == true &&
            playlistPage?.continuation != null && !playlistLoadingMore) {
            val current = playlistPage ?: return
            playlistLoadingMore = true
            scope.launch {
                try {
                    var combined = current.videos.distinctBy(Video::id)
                    var continuation = current.continuation
                    var nextVideo: Video? = null
                    var pagesFetched = 0
                    while (pagesFetched < 10 && continuation != null && nextVideo == null) {
                        val page = searchRepository.loadMorePlaylist(current.playlist.url, continuation)
                        combined = (combined + page.videos).distinctBy(Video::id)
                        val index = combined.indexOfFirst { it.id == currentVideoId }
                        nextVideo = combined.getOrNull(index + 1).takeIf { index >= 0 }
                        continuation = page.continuation
                        pagesFetched++
                        if (requestAtEnd != playbackRequest || selectedVideo?.id != currentVideoId) return@launch
                    }
                    playlistPage = current.copy(videos = combined, continuation = continuation)
                    autoplayItems = combined
                    autoplayIndex = combined.indexOfFirst { it.id == currentVideoId }
                    if (nextVideo != null) {
                        openVideo(nextVideo, autoplayItemsForVideo = combined, isAutoplayTransition = true)
                    } else if (playQueue.isNotEmpty()) {
                        playNext(isAutoplayTransition = true)
                    } else if (continuation != null) {
                        playbackError = "More playlist items are available; continue playback from the playlist."
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (exception: Exception) {
                    if (requestAtEnd == playbackRequest && selectedVideo?.id == currentVideoId) {
                        playbackError = exception.message ?: "The next playlist page could not be loaded."
                        if (playQueue.isNotEmpty()) playNext(isAutoplayTransition = true)
                    }
                } finally {
                    playlistLoadingMore = false
                }
            }
            return
        }
        if (!autoplayListIsExplicit && searchOpen && activeSearchQuery.isNotBlank() &&
            results.any { it.id == currentVideoId } &&
            searchContinuation != null && !loadingMoreSearch) {
            val continuationAtEnd = searchContinuation ?: return
            loadingMoreSearch = true
            scope.launch {
                try {
                    var combined = results.distinctBy(Video::id)
                    var continuation: SearchContinuation? = continuationAtEnd
                    var nextVideo: Video? = null
                    var pagesFetched = 0
                    while (pagesFetched < 10 && continuation != null && nextVideo == null) {
                        val page = searchRepository.searchVideos(activeSearchQuery, continuation)
                        combined = (combined + page.videos).distinctBy(Video::id)
                        val index = combined.indexOfFirst { it.id == currentVideoId }
                        nextVideo = combined.getOrNull(index + 1).takeIf { index >= 0 }
                        continuation = page.continuation
                        pagesFetched++
                        if (requestAtEnd != playbackRequest || selectedVideo?.id != currentVideoId) return@launch
                    }
                    results = combined
                    searchContinuation = continuation
                    autoplayItems = combined
                    autoplayIndex = combined.indexOfFirst { it.id == currentVideoId }
                    if (nextVideo != null) {
                        openVideo(nextVideo, autoplayItemsForVideo = combined, isAutoplayTransition = true)
                    } else if (playQueue.isNotEmpty()) {
                        playNext(isAutoplayTransition = true)
                    } else if (continuation != null) {
                        playbackError = "More search results are available; continue playback from the results."
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (exception: Exception) {
                    if (requestAtEnd == playbackRequest && selectedVideo?.id == currentVideoId) {
                        playbackError = exception.message ?: "More search results could not be loaded."
                        if (playQueue.isNotEmpty()) playNext(isAutoplayTransition = true)
                    }
                } finally {
                    loadingMoreSearch = false
                }
            }
            return
        }
        if (playQueue.isNotEmpty()) playNext(isAutoplayTransition = true)
    }

    // Activity-lifetime observer owns STATE_ENDED across watch and floating surfaces.
    SideEffect { onPlaybackEndedChanged(::handleVideoEnded) }

    fun toggleSubscription(video: Video) {
        val channelId = video.channelId ?: return
        val isSubscribed = channelId in subscribedChannelIds
        scope.launch {
            runCatching {
                if (isSubscribed) {
                    vidxlyDao.removeSubscription(channelId)
                    vidxlyDao.removeChannelFeed(channelId)
                } else {
                    vidxlyDao.saveSubscription(
                        app.vidxtube.core.database.SubscriptionEntity(
                            channelId,
                            video.channelName ?: channelId,
                            "https://www.youtube.com/feeds/videos.xml?channel_id=$channelId",
                            null,
                            System.currentTimeMillis()
                        )
                    )
                }
            }.onSuccess {
                subscriptionMessage = if (isSubscribed) "Channel removed from subscriptions."
                    else "Channel added to subscriptions."
            }.onFailure {
                subscriptionMessage = it.localizedMessage ?: "Subscription could not be updated."
            }
        }
    }

    fun toggleSubscription(channel: YouTubeChannelSummary) {
        val isSubscribed = channel.id in subscribedChannelIds
        scope.launch {
            runCatching {
                if (isSubscribed) {
                    vidxlyDao.removeSubscription(channel.id)
                    vidxlyDao.removeChannelFeed(channel.id)
                } else {
                    vidxlyDao.saveSubscription(
                        app.vidxtube.core.database.SubscriptionEntity(
                            channel.id,
                            channel.name,
                            "https://www.youtube.com/feeds/videos.xml?channel_id=${channel.id}",
                            null,
                            System.currentTimeMillis()
                        )
                    )
                }
            }.onSuccess {
                subscriptionMessage = if (isSubscribed) "Channel removed from subscriptions."
                    else "Channel added to subscriptions."
            }.onFailure {
                subscriptionMessage = it.localizedMessage ?: "Subscription could not be updated."
            }
        }
    }

    BackHandler(enabled = aboutOpen || playerFullscreen || selectedVideo != null || selectedPlaylist != null || browsingChannel != null) {
        when {
            aboutOpen -> aboutOpen = false
            playerFullscreen -> { playerFullscreen = false; onFullscreenChanged(false) }
            selectedVideo != null -> if (playerExpanded) playerExpanded = false else closePlayer()
            selectedPlaylist != null -> {
                selectedPlaylist = null
                playlistPage = null
                playlistError = null
            }
            browsingChannel != null -> {
                browsingChannel = null
                browsingChannelProfile = null
                browsingChannelTab = null
                browsingChannelVideos = emptyList()
                browsingChannelPlaylists = emptyList()
                browsingChannelContinuation = null
                browsingChannelError = null
            }
        }
    }

    fun submitSearch() {
        val cleanQuery = query.trim()
        if (cleanQuery.isEmpty() || loading) return
        focusManager.clearFocus()
        loading = true
        error = null
        searchNotice = null
        results = emptyList()
        playlistResults = emptyList()
        channelResults = emptyList()
        searchContinuation = null
        playlistSearchContinuation = null
        channelSearchContinuation = null
        browsingChannel = null
        browsingChannelProfile = null
        browsingChannelTab = null
        browsingChannelVideos = emptyList()
        browsingChannelPlaylists = emptyList()
        browsingChannelContinuation = null
        browsingChannelLoadingMore = false
        browsingChannelError = null
        selectedPlaylist = null
        playlistPage = null
        hasSearched = true
        activeSearchQuery = cleanQuery
        restoredSearchQuery = cleanQuery
        uiState.edit().putBoolean("search_open", true).putString("last_search_query", cleanQuery).apply()

        suspend fun <T> searchSource(block: suspend () -> T): Result<T> = try {
            Result.success(block())
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (exception: Exception) {
            Result.failure(exception)
        }

        scope.launch {
            try {
                val (videoResult, playlistResult, channelResult) = kotlinx.coroutines.coroutineScope {
                    val videos = async { searchSource { searchRepository.searchVideos(cleanQuery) } }
                    val playlists = async { searchSource { searchRepository.searchPlaylists(cleanQuery) } }
                    val channels = async { searchSource { searchRepository.searchChannels(cleanQuery) } }
                    Triple(videos.await(), playlists.await(), channels.await())
                }
                videoResult.onSuccess { page ->
                    results = page.videos
                    searchContinuation = page.continuation
                }
                playlistResult.onSuccess { page ->
                    playlistResults = page.playlists
                    playlistSearchContinuation = page.continuation
                }
                channelResult.onSuccess { page ->
                    channelResults = page.channels
                    channelSearchContinuation = page.continuation
                }
                val failures = buildList {
                    if (videoResult.isFailure) add("videos")
                    if (playlistResult.isFailure) add("playlists")
                    if (channelResult.isFailure) add("channels")
                }
                if (failures.size == 3) {
                    error = "YouTube search is temporarily unavailable. Please try again."
                    searchNotice = listOfNotNull(
                        videoResult.exceptionOrNull()?.message,
                        playlistResult.exceptionOrNull()?.message,
                        channelResult.exceptionOrNull()?.message
                    ).firstOrNull()
                } else if (failures.isNotEmpty()) {
                    searchNotice = "Some ${failures.joinToString(", ")} results could not be loaded. Other results are still available."
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } finally {
                loading = false
            }
        }
    }

    LaunchedEffect(searchOpen, hasSearched, activeSearchQuery, loading) {
        if (searchOpen && hasSearched && activeSearchQuery.isNotBlank() && !loading &&
            restoredSearchQuery != activeSearchQuery &&
            results.isEmpty() && playlistResults.isEmpty() && channelResults.isEmpty()) {
            query = activeSearchQuery
            restoredSearchQuery = activeSearchQuery
            submitSearch()
        }
    }

    fun loadMoreSearch() {
        val continuation = searchContinuation ?: return
        if (loadingMoreSearch) return
        loadingMoreSearch = true
        scope.launch {
            try {
                val page = searchRepository.searchVideos(activeSearchQuery, continuation)
                results = (results + page.videos).distinctBy { it.id }
                searchContinuation = page.continuation
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (exception: Exception) {
                if (results.isEmpty()) error = exception.message ?: "More search results could not be loaded."
            } finally {
                loadingMoreSearch = false
            }
        }
    }

    fun loadMoreChannelSearch() {
        val continuation = channelSearchContinuation ?: return
        if (loadingMoreChannelSearch) return
        loadingMoreChannelSearch = true
        scope.launch {
            try {
                val page = searchRepository.searchChannels(activeSearchQuery, continuation)
                channelResults = (channelResults + page.channels).distinctBy { it.id }
                channelSearchContinuation = page.continuation
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (exception: Exception) {
                if (channelResults.isEmpty() && results.isEmpty() && playlistResults.isEmpty()) {
                    error = exception.message ?: "More channels could not be loaded."
                }
            } finally {
                loadingMoreChannelSearch = false
            }
        }
    }

    fun openChannel(channel: YouTubeChannelSummary) {
        browsingChannel = channel
        browsingChannelProfile = null
        browsingChannelTab = null
        browsingChannelVideos = emptyList()
        browsingChannelPlaylists = emptyList()
        browsingChannelContinuation = null
        browsingChannelLoadingMore = false
        browsingChannelError = null
        browsingChannelLoading = true
        scope.launch {
            try {
                val profile = searchRepository.loadChannelProfile(channel.url)
                browsingChannelProfile = profile
                browsingChannel = profile.channel
                val tab = profile.tabs.firstOrNull { it.id == "videos" }
                    ?: profile.tabs.firstOrNull { it.id == "home" }
                    ?: profile.tabs.firstOrNull()
                browsingChannelTab = tab
                if (tab != null && tab.id != "about" && tab.id != "community") {
                    val page = searchRepository.loadChannelTab(tab.url)
                    browsingChannelVideos = page.videos
                    browsingChannelPlaylists = page.playlists
                    browsingChannelContinuation = page.continuation
                } else if (tab == null) {
                    val feed = channelFeedRepository.latestForChannel(profile.channel.id)
                    feed.onSuccess { browsingChannelVideos = it.distinctBy(Video::id) }
                        .onFailure { browsingChannelError = it.message ?: "Channel uploads could not be loaded." }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (exception: Exception) {
                // Keep channel discovery useful when the richer channel extractor is unavailable.
                val feed = runCatching { channelFeedRepository.latestForChannel(channel.id) }.getOrNull()
                if (feed != null) {
                    feed.onSuccess { browsingChannelVideos = it.distinctBy(Video::id) }
                        .onFailure { browsingChannelError = it.message ?: exception.message ?: "Channel uploads could not be loaded." }
                } else {
                    browsingChannelError = exception.message ?: "Channel could not be loaded."
                }
            } finally {
                browsingChannelLoading = false
            }
        }
    }

    fun selectChannelTab(tab: YouTubeChannelTab) {
        if (tab == browsingChannelTab || browsingChannelLoading) return
        browsingChannelTab = tab
        browsingChannelVideos = emptyList()
        browsingChannelPlaylists = emptyList()
        browsingChannelContinuation = null
        browsingChannelError = null
        if (tab.id == "about" || tab.id == "community") return
        browsingChannelLoading = true
        scope.launch {
            try {
                val page = searchRepository.loadChannelTab(tab.url)
                browsingChannelVideos = page.videos
                browsingChannelPlaylists = page.playlists
                browsingChannelContinuation = page.continuation
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (exception: Exception) {
                browsingChannelError = exception.message ?: "Channel tab could not be loaded."
            } finally {
                browsingChannelLoading = false
            }
        }
    }

    fun loadMoreChannelTab() {
        val tab = browsingChannelTab ?: return
        val continuation = browsingChannelContinuation ?: return
        if (browsingChannelLoadingMore) return
        browsingChannelLoadingMore = true
        scope.launch {
            try {
                val page = searchRepository.loadMoreChannelTab(tab.url, continuation)
                browsingChannelVideos = (browsingChannelVideos + page.videos).distinctBy(Video::id)
                browsingChannelPlaylists = (browsingChannelPlaylists + page.playlists).distinctBy { it.id }
                browsingChannelContinuation = page.continuation
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (exception: Exception) {
                browsingChannelError = exception.message ?: "More channel items could not be loaded."
            } finally {
                browsingChannelLoadingMore = false
            }
        }
    }

    fun loadMorePlaylistSearch() {
        val continuation = playlistSearchContinuation ?: return
        if (loadingMorePlaylistSearch) return
        loadingMorePlaylistSearch = true
        scope.launch {
            try {
                val page = searchRepository.searchPlaylists(activeSearchQuery, continuation)
                playlistResults = (playlistResults + page.playlists).distinctBy { it.id }
                playlistSearchContinuation = page.continuation
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (exception: Exception) {
                if (playlistResults.isEmpty() && results.isEmpty()) error = exception.message ?: "More playlists could not be loaded."
            } finally {
                loadingMorePlaylistSearch = false
            }
        }
    }

    fun openPlaylist(playlist: YouTubePlaylistSummary) {
        selectedPlaylist = playlist
        playlistPage = null
        playlistError = null
        playlistLoading = true
        scope.launch {
            try {
                playlistPage = searchRepository.loadPlaylist(playlist.url)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (exception: Exception) {
                playlistError = exception.message ?: "Playlist could not be loaded."
            } finally {
                playlistLoading = false
            }
        }
    }

    fun loadMorePlaylist() {
        val current = playlistPage ?: return
        val continuation = current.continuation ?: return
        if (playlistLoadingMore) return
        playlistLoadingMore = true
        scope.launch {
            try {
                val next = searchRepository.loadMorePlaylist(current.playlist.url, continuation)
                playlistPage = current.copy(
                    videos = (current.videos + next.videos).distinctBy { it.id },
                    continuation = next.continuation
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (exception: Exception) {
                playlistError = exception.message ?: "More playlist videos could not be loaded."
            } finally {
                playlistLoadingMore = false
            }
        }
    }

    val scheme = InfinityOrganTheme.colors(
        if (experienceMode == ExperienceMode.MUSIC) InfinityOrgan.SWARLYX else InfinityOrgan.VIDXLY
    )

    fun switchExperience(center: Offset? = null) {
        if (morphBusy) return
        val enteringSwarlyx = experienceMode != ExperienceMode.MUSIC
        val current = selectedVideo
        val wasPlayingBeforeMorph = currentPlaybackPlayWhenReady
        val handoff = ExperienceHandoffPolicy.decide(
            enteringMusic = enteringSwarlyx,
            currentStreamIsAudioOnly = audioOnlyMode,
            currentPositionMs = currentPlaybackPositionMs,
            playWhenReady = currentPlaybackPlayWhenReady
        )
        morphBusy = true
        morphOrigin = if (enteringSwarlyx) InfinityOrgan.VIDXLY else InfinityOrgan.SWARLYX
        if (center != null) morphCenter = center
        morphTrigger += 1
        morphRefractionActive = true
        hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
        performQuantumMorphHaptic(context)
        if (enteringSwarlyx && autoPipOnMorph && current != null && !audioOnlyMode && wasPlayingBeforeMorph) {
            enterPictureInPictureSafely()
        }
        val morphStartedAt = android.os.SystemClock.uptimeMillis()

        // The same service-owned Media3 session is retained across both organs.
        // A video source yields before Swarlyx can take over; a return from an
        // audio-only track resolves a video rendition before VidxLY is shown.
        organTransitionScope.launch {
            // The root NavHost swap is aligned to the exact 180 ms midpoint of the 350 ms shockwave.
            delay(180L)
            try {
                organCoordinator.morph(
                    destination = if (enteringSwarlyx) MediaOrgan.SWARLYX else MediaOrgan.VIDXLY,
                    yieldSource = { source, destination ->
                        if (OrganHandoffPolicy.shouldPauseSource(
                                source = source,
                                destination = destination,
                                sourceIsAudioOnly = audioOnlyMode,
                                sourceWasPlaying = wasPlayingBeforeMorph
                            )) {
                            PlaybackCommands.pauseForOrganHandoff(context)
                            if (OrganHandoffPolicy.pausesVideoForMusicMorph(
                                    source, destination, audioOnlyMode, wasPlayingBeforeMorph
                                )) {
                                handoffPausedPlayback = true
                            }
                        }
                    },
                    activateDestination = { _, destination ->
                        if (destination == MediaOrgan.VIDXLY && current != null) {
                            if (handoff.resolveVideoRendition) {
                                openVideo(
                                    video = current,
                                    requestedResumePositionMs = handoff.resumePositionMs,
                                    autoplayItemsForVideo = autoplayItems.takeIf { it.isNotEmpty() },
                                    audioOnlyRequested = false,
                                    playWhenReady = handoff.playWhenReady
                                )
                            } else if (handoffPausedPlayback) {
                                PlaybackCommands.resumeAfterOrganHandoff(context)
                                handoffPausedPlayback = false
                            }
                        }
                    }
                )
                // Keep each personality's independent navigation/saveable state.
                experienceMode = if (enteringSwarlyx) ExperienceMode.MUSIC else ExperienceMode.VIDEO
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                searchNotice = failure.message?.take(180) ?: "The organ transition could not complete."
            } finally {
                // Anchor the guard to the original touch timestamp; coordinator work
                // cannot extend the 350 ms visual lock beyond the shockwave timeline.
                val remainingMorphMs = (350L -
                    (android.os.SystemClock.uptimeMillis() - morphStartedAt)).coerceAtLeast(0L)
                if (remainingMorphMs > 0L) delay(remainingMorphMs)
                morphBusy = false
            }
        }
    }

    MaterialTheme(colorScheme = scheme) {
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                renderEffect = if (Build.VERSION.SDK_INT >= 33 && morphRefractionActive) {
                    morphRefractionShader?.let { shader ->
                        PlatformRenderEffect.createRuntimeShaderEffect(shader, "content").asComposeRenderEffect()
                    }
                } else null
            }
        ) {
        if (experienceMode == ExperienceMode.MUSIC) {
                    shellStateHolder.SaveableStateProvider("swarlyx") {
                        SwarlyxExperienceShell(onTransform = { switchExperience() }) { shellModifier ->
                                                            SwarlyxScreen(
                                                            dao = organVaults.swarlyx,
                                                            onTransform = { switchExperience() },
                                                            repeatMode = audioRepeatMode,
                                                            shuffleEnabled = audioShuffleEnabled,
                                                            shuffleOrder = audioShuffleOrder,
                                                            onRepeatModeChange = { audioRepeatMode = it },
                                                            onShuffleChange = { enabled ->
                                                                audioShuffleEnabled = enabled
                                                                audioShuffleOrder = if (enabled && audioQueueItems.isNotEmpty()) {
                                                                    val current = audioQueueItems.indexOfFirst { it.id == selectedVideo?.id }
                                                                        .takeIf { it >= 0 } ?: 0
                                                                    listOf(current) + audioQueueItems.indices.filter { it != current }.shuffled()
                                                                } else emptyList()
                                                            },
                                                            onQueueChanged = { tracks ->
                                                                val videos = tracks.map { track ->
                                                                    Video(
                                                                        id = track.videoId, title = track.title,
                                                                        channelId = track.artistId, channelName = track.artistName,
                                                                        thumbnailUrl = track.artworkUrl,
                                                                        durationSeconds = track.durationMs?.div(1_000L),
                                                                        url = track.watchUrl
                                                                    )
                                                                }
                                                                audioQueueItems = videos
                                                                val currentAudioIndex = videos.indexOfFirst { it.id == selectedVideo?.id }
                                                                audioShuffleOrder = if (audioShuffleEnabled && currentAudioIndex >= 0) {
                                                                    listOf(currentAudioIndex) + videos.indices.filter { it != currentAudioIndex }.shuffled()
                                                                } else emptyList()
                                                            },
                                                            onPlay = { tracks, selectedIndex ->
                                                                val videos = tracks.map { track ->
                                                                    Video(
                                                                        id = track.videoId,
                                                                        title = track.title,
                                                                        channelId = track.artistId,
                                                                        channelName = track.artistName,
                                                                        thumbnailUrl = track.artworkUrl,
                                                                        durationSeconds = track.durationMs?.div(1_000L),
                                                                        url = track.watchUrl
                                                                    )
                                                                }
                                                                val selected = videos.getOrNull(selectedIndex)
                                                                if (selected != null) {
                                                                    audioQueueItems = videos
                                                                    audioShuffleOrder = if (audioShuffleEnabled) {
                                                                        listOf(selectedIndex) + videos.indices.filter { it != selectedIndex }.shuffled()
                                                                    } else emptyList()
                                                                    currentPlaybackPlayWhenReady = true
                                                                    openVideo(
                                                                        selected,
                                                                        audioOnlyRequested = true,
                                                                        updateAutoplayContext = false,
                                                                        playWhenReady = true
                                                                    )
                                                                }
                                                            },
                                                            onPlaybackSnapshot = { positionMs, playWhenReady, isPlaying ->
                                                                currentPlaybackPositionMs = positionMs.coerceAtLeast(0L)
                                                                currentPlaybackPlayWhenReady = playWhenReady
                                                                onPlaybackPlayingChanged(isPlaying)
                                                            },
                                                            onTrackTransition = { mediaId ->
                                                                audioQueueItems.firstOrNull { it.id == mediaId }?.let { track ->
                                                                    selectedVideo = track
                                                                    currentPlaybackPositionMs = 0L
                                                                    autoRefreshAttemptedVideoId = null
                                                                    autoRefreshAttemptCount = 0
                                                                }
                                                            },
                                                            onRecoverableStreamError = { positionMs ->
                                                                val current = selectedVideo
                                                                if (current == null) {
                                                                    false
                                                                } else if (autoRefreshAttemptedVideoId != current.id) {
                                                                    // Expiring signed URLs affect both video and audio renditions.
                                                                    // Re-extract once before stepping through alternate renditions.
                                                                    autoRefreshAttemptedVideoId = current.id
                                                                    autoRefreshAttemptCount = 1
                                                                    openVideo(
                                                                        current,
                                                                        positionMs,
                                                                        isAutomaticRefresh = true,
                                                                        audioOnlyRequested = audioOnlyMode,
                                                                        playWhenReady = currentPlaybackPlayWhenReady
                                                                    )
                                                                    true
                                                                } else {
                                                                    val fallbackIndex = if (audioOnlyMode) {
                                                                        AudioStreamSelector.fallbackIndex(streamVariants, selectedStreamIndex)
                                                                    } else {
                                                                        StreamVariantSelector.fallbackIndex(streamVariants, selectedStreamIndex)
                                                                    }
                                                                    val fallback = fallbackIndex?.let(streamVariants::getOrNull)
                                                                    val nextRecoveryAttempt = StreamRecoveryPolicy.nextFallbackAttemptCount(
                                                                        autoRefreshAttemptCount,
                                                                        fallbackAvailable = fallback != null
                                                                    )
                                                                    if (nextRecoveryAttempt != null && fallbackIndex != null && fallback != null) {
                                                                        autoRefreshAttemptCount = nextRecoveryAttempt
                                                                        selectedStreamIndex = fallbackIndex
                                                                        resumePositionMs = positionMs.coerceAtLeast(0L)
                                                                        currentPlaybackPositionMs = resumePositionMs
                                                                        streamUrl = fallback.url
                                                                        streamMimeType = fallback.mimeType
                                                                        streamAudioUrl = fallback.audioUrl
                                                                        streamHeaders = fallback.httpHeaders
                                                                        streamAudioHeaders = fallback.audioHeaders
                                                                        true
                                                                    } else false
                                                                }
                                                            },
                                                            modifier = shellModifier
                                                            )
                                                        }
                    }
        } else {
            shellStateHolder.SaveableStateProvider("vidxsrot") {
        Scaffold(
            containerColor = scheme.background,
            topBar = {
                if (!inPipMode && !playerFullscreen && experienceMode == ExperienceMode.VIDEO) TopAppBar(
                    title = {
                        Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                            Text(if (aboutOpen) "About SROT × INFINITY" else if (experienceMode == ExperienceMode.MUSIC) "SWARLYX" else selectedPlaylist?.title ?: browsingChannel?.name ?: if (searchOpen) "Search" else "SROT × INFINITY",
                                style = MaterialTheme.typography.titleLarge)
                            if (selectedVideo == null || !playerExpanded) {
                                Text(if (experienceMode == ExperienceMode.MUSIC) "LISTEN WITHOUT LIMITS" else "WATCH WITHOUT THE NOISE",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    },
                    navigationIcon = {
                        if (aboutOpen) {
                            TextButton(onClick = { aboutOpen = false }) { Text("Back") }
                        } else if (browsingChannel != null) {
                            TextButton(onClick = { browsingChannel = null; browsingChannelProfile = null; browsingChannelTab = null; browsingChannelVideos = emptyList(); browsingChannelPlaylists = emptyList(); browsingChannelContinuation = null; browsingChannelError = null }) { Text("Back") }
                        }
                    },
                    actions = {
                        IconButton(onClick = { switchExperience() }) {
                            Icon(Icons.Default.MusicNote, contentDescription = if (experienceMode == ExperienceMode.MUSIC) "Switch to SROT × INFINITY" else "Transform to Swarlyx")
                        }
                        IconButton(onClick = { aboutOpen = true; searchOpen = false }) {
                            Icon(Icons.Default.Info, contentDescription = "About SROT × INFINITY")
                        }
                        IconButton(onClick = {
                            searchOpen = !searchOpen
                            if (!searchOpen) {
                                query = ""; activeSearchQuery = ""; results = emptyList(); playlistResults = emptyList(); channelResults = emptyList(); selectedPlaylist = null; playlistPage = null; error = null; hasSearched = false; restoredSearchQuery = ""
                            }
                        }) { Icon(Icons.Default.Search, contentDescription = "Search videos") }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = scheme.background,
                        scrolledContainerColor = scheme.surface
                    )
                )
            },
            bottomBar = {
                if (!inPipMode && !playerFullscreen && !aboutOpen && experienceMode == ExperienceMode.VIDEO && (selectedVideo == null || !playerExpanded)) {
                    NavigationBar(
                        containerColor = scheme.surface,
                        contentColor = scheme.onSurface,
                        tonalElevation = 0.dp
                    ) {
                        NavigationBarItem(destination == Destination.HOME, { destination = Destination.HOME; searchOpen = false }, { Icon(Icons.Default.Home, null) }, label = { Text("Home") })
                        NavigationBarItem(destination == Destination.EXPLORE, { destination = Destination.EXPLORE; searchOpen = false }, { Icon(Icons.Default.Explore, null) }, label = { Text("Explore") })
                        NavigationBarItem(destination == Destination.SUBSCRIPTIONS, { destination = Destination.SUBSCRIPTIONS; searchOpen = false }, { Icon(Icons.Default.Subscriptions, null) }, label = { Text("Subscriptions") })
                        NavigationBarItem(destination == Destination.LIBRARY, { destination = Destination.LIBRARY; searchOpen = false }, { Icon(Icons.Default.LibraryMusic, null) }, label = { Text("Library") })
                    }
                }
            }
        ) { padding ->
            when {
                aboutOpen -> AboutScreen(modifier = Modifier.fillMaxSize().padding(padding))
                selectedVideo != null && playerExpanded && experienceMode == ExperienceMode.VIDEO -> {
                    val video = selectedVideo!!
                    LazyColumn(
                        state = watchPageListState,
                        modifier = Modifier.fillMaxSize().padding(padding),
                        contentPadding = PaddingValues(bottom = 28.dp)
                    ) {
                        item {
                            Box(if (playerFullscreen) Modifier.fillParentMaxSize() else Modifier.fillMaxWidth()) {
                            when {
                                resolving -> {
                                    Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f), contentAlignment = Alignment.Center) {
                                        CircularProgressIndicator()
                                    }
                                    Text("Loading video…", Modifier.padding(16.dp),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                streamUrl != null -> key(surfaceRebindVersion) { PlayerSurface(
                                    streamUrl = streamUrl!!, audioUrl = streamAudioUrl, videoMimeType = streamMimeType, title = video.title, mediaId = video.id,
                                    startPositionMs = resumePositionMs,
                                    videoHeaders = streamHeaders,
                                    audioHeaders = streamAudioHeaders,
                                    captions = captionTracks,
                                    streamVariants = streamVariants,
                                    selectedStreamIndex = selectedStreamIndex,
                                    canPrevious = autoplayIndex > 0 && autoplayItems.getOrNull(autoplayIndex - 1) != null,
                                    canNext = autoplayIndex >= 0 && autoplayIndex < autoplayItems.lastIndex,
                                    onPrevious = {
                                        autoplayItems.getOrNull(autoplayIndex - 1)?.let { previous ->
                                            openVideo(previous, autoplayItemsForVideo = autoplayItems,
                                                isAutoplayTransition = true, playWhenReady = true)
                                        }
                                    },
                                    onNext = {
                                        autoplayItems.getOrNull(autoplayIndex + 1)?.let { next ->
                                            openVideo(next, autoplayItemsForVideo = autoplayItems,
                                                isAutoplayTransition = true, playWhenReady = true)
                                        } ?: playNext(isAutoplayTransition = true)
                                    },
                                    onSelectStream = { index, positionMs, wasPlaying ->
                                        streamVariants.getOrNull(index)?.let { variant ->
                                            resumePositionMs = positionMs.coerceAtLeast(0L)
                                            currentPlaybackPositionMs = resumePositionMs
                                            currentPlaybackPlayWhenReady = wasPlaying
                                            selectedStreamIndex = index
                                            scope.launch { PlaybackPreferences.setPreferredVideoHeight(context, variant.height) }
                                            streamUrl = variant.url
                                            streamMimeType = variant.mimeType
                                            streamAudioUrl = variant.audioUrl
                                            streamHeaders = variant.httpHeaders
                                            streamAudioHeaders = variant.audioHeaders
                                        }
                                    },
                                    sponsorBlockEnabled = sponsorBlockEnabled,
                                    sponsorCategories = sponsorCategories,
                                    onSponsorBlockEnabledChange = { enabled ->
                                        val refreshId = ++sponsorRefreshGeneration
                                        scope.launch {
                                            PlaybackPreferences.setSponsorBlockEnabled(context, enabled)
                                            val segments = if (enabled) communityApi.sponsorSegments(video.id, sponsorCategories).getOrDefault(emptyList()) else emptyList()
                                            if (refreshId == sponsorRefreshGeneration && selectedVideo?.id == video.id) {
                                                sponsorSegments = segments
                                                PlaybackCommands.updateSponsorSegments(context.applicationContext,
                                                    segments.map { it.startSeconds to it.endSeconds })
                                            }
                                        }
                                    },
                                    onSponsorCategoriesChange = { updated ->
                                        val refreshId = ++sponsorRefreshGeneration
                                        scope.launch {
                                            PlaybackPreferences.setSponsorCategories(context, updated)
                                            if (sponsorBlockEnabled) {
                                                val segments = communityApi.sponsorSegments(video.id, updated).getOrDefault(emptyList())
                                                if (refreshId == sponsorRefreshGeneration && selectedVideo?.id == video.id) {
                                                    sponsorSegments = segments
                                                    PlaybackCommands.updateSponsorSegments(context.applicationContext,
                                                        segments.map { it.startSeconds to it.endSeconds })
                                                }
                                            }
                                        }
                                    },
                                    sponsorSegments = sponsorSegments,
                                    sponsorVoteStatus = sponsorVoteStatus,
                                    branding = deArrowCandidates,
                                    communityApi = communityApi,
                                    onBrandingRefresh = { refreshed ->
                                        deArrowCandidates = refreshed
                                        deArrowTitle = refreshed?.title
                                    },
                                    onSponsorSegmentsRefresh = { refreshed ->
                                        if (selectedVideo?.id == video.id) {
                                            sponsorRefreshGeneration += 1L
                                            sponsorSegments = refreshed
                                            PlaybackCommands.updateSponsorSegments(context.applicationContext,
                                                refreshed.map { it.startSeconds to it.endSeconds })
                                        }
                                    },
                                    onVoteSponsorSegment = { segment, upvote ->
                                        scope.launch {
                                            val result = communityApi.voteOnSponsorSegment(
                                                segment.uuid, sponsorBlockLocalUserId(context), upvote
                                            )
                                            if (selectedVideo?.id == video.id) {
                                                sponsorVoteStatus = result.fold(
                                                    { if (upvote) "Upvote submitted to SponsorBlock." else "Downvote submitted to SponsorBlock." },
                                                    { "SponsorBlock vote failed: ${it.message ?: "service unavailable"}" }
                                                )
                                            }
                                        }
                                    },
                                    chapters = streamChapters,
                                    storyboard = storyboardPreview,
                                    artist = video.channelName,
                                    artworkUri = video.thumbnailUrl,
                                    audioOnlyMode = audioOnlyMode,
                                    startPlayback = false, // shared coordinator starts both video and audio experiences
                                    onPlayingChanged = onPlaybackPlayingChanged,
                                    onProgress = { position, duration ->
                                        currentPlaybackPositionMs = position.coerceAtLeast(0L)
                                        scope.launch {
                                            runCatching { vidxlyDao.recordHistory(WatchHistoryEntity(
                                                videoId = video.id, title = video.title, channelName = video.channelName,
                                                thumbnailUrl = video.thumbnailUrl, resumePositionMs = position.coerceAtLeast(0L),
                                                durationMs = duration.takeIf { it > 0L }, watchedAt = System.currentTimeMillis()
                                            )) }
                                        }
                                    },
                                    onEnded = ::handleVideoEnded,
                                    onRetry = { openVideo(video) },
                                    onRecoverableStreamError = { position ->
                                        if (autoRefreshAttemptedVideoId != video.id) {
                                            autoRefreshAttemptedVideoId = video.id
                                            autoRefreshAttemptCount = 1
                                            openVideo(video, position, isAutomaticRefresh = true)
                                            true
                                        } else {
                                            val fallbackIndex = StreamVariantSelector.fallbackIndex(
                                                streamVariants, selectedStreamIndex
                                            )
                                            val fallback = fallbackIndex?.let(streamVariants::getOrNull)
                                            val nextRecoveryAttempt = StreamRecoveryPolicy.nextFallbackAttemptCount(
                                                autoRefreshAttemptCount,
                                                fallbackAvailable = fallback != null
                                            )
                                            if (nextRecoveryAttempt != null && fallbackIndex != null && fallback != null) {
                                                autoRefreshAttemptCount = nextRecoveryAttempt
                                                selectedStreamIndex = fallbackIndex
                                                scope.launch { PlaybackPreferences.setPreferredVideoHeight(context, fallback.height) }
                                                resumePositionMs = position.coerceAtLeast(0L)
                                                streamUrl = fallback.url
                                                streamMimeType = fallback.mimeType
                                                streamAudioUrl = fallback.audioUrl
                                                streamHeaders = fallback.httpHeaders
                                                streamAudioHeaders = fallback.audioHeaders
                                                true
                                            } else false
                                        }
                                    },
                                    onCollapse = { leftCorner ->
                                        if (playerFullscreen) { playerFullscreen = false; onFullscreenChanged(false) }
                                        miniPlayerOnLeft = leftCorner
                                        playerExpanded = false
                                    },
                                    onPopOut = enterPictureInPictureSafely,
                                    onControllerChanged = onPipSurfaceControllerChanged,
                                    onDismiss = { if (playerFullscreen) { playerFullscreen = false; onFullscreenChanged(false) }; closePlayer() },
                                    inPipMode = inPipMode,
                                    fullScreen = playerFullscreen,
                                    onToggleFullscreen = { enabled -> playerFullscreen = enabled; onFullscreenChanged(enabled) },
                                    autoPipOnMorph = autoPipOnMorph,
                                    onAutoPipOnMorphChange = { enabled ->
                                        autoPipOnMorph = enabled
                                        uiState.edit().putBoolean("auto_pip_on_morph", enabled).apply()
                                    }
                                ) }
                                playbackError != null -> Column(Modifier.fillMaxWidth().padding(20.dp)) {
                                    Text("Playback couldn't start", style = MaterialTheme.typography.titleLarge,
                                        color = MaterialTheme.colorScheme.error)
                                    Spacer(Modifier.height(8.dp))
                                    Text(playbackError!!)
                                    Spacer(Modifier.height(12.dp))
                                    Button(onClick = { openVideo(video) }) { Text("Try again") }
                                }
                            }
                            }
                            if (!inPipMode && !playerFullscreen) Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                // Keep the watch surface focused: title, useful metadata and creator.
                                Text(deArrowTitle ?: video.title, style = MaterialTheme.typography.titleMedium,
                                    maxLines = 2)
                                val metadata = buildList {
                                    video.viewCount?.takeIf { it >= 0 }?.let { add("${formatCount(it)} views") }
                                    video.durationSeconds?.takeIf { it >= 0 }?.let { add(formatDuration(it)) }
                                }
                                if (metadata.isNotEmpty()) {
                                    Text(metadata.joinToString(" · "), style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                val creatorChannelId = video.channelId
                                app.vidxtube.feature.watch.WatchChannelHeader(
                                    channel = video.channelName ?: "Unknown channel",
                                    isSubscribed = creatorChannelId?.let { it in subscribedChannelIds },
                                    onOpenChannel = { creatorChannelId?.let { id -> openChannel(YouTubeChannelSummary(id, video.channelName ?: "Unknown channel", null, "https://www.youtube.com/channel/$id")) } },
                                    onToggleSubscription = { if (creatorChannelId != null) toggleSubscription(video) }
                                )
                                returnDislikeStats?.let { stats ->
                                    Surface(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = MaterialTheme.shapes.large,
                                        color = MaterialTheme.colorScheme.surfaceVariant
                                    ) {
                                        Row(
                                            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp),
                                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                Text("Community rating", style = MaterialTheme.typography.labelMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                Text(
                                                    "${formatCount(stats.likes)} likes  ·  ${formatCount(stats.dislikes)} dislikes",
                                                    style = MaterialTheme.typography.bodyMedium
                                                )
                                            }
                                            stats.likeRatioPercent?.let { ratio ->
                                                Text(
                                                    "${String.format(java.util.Locale.US, "%.1f", ratio)}% positive",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                    }
                                }
                                subscriptionMessage?.let {
                                    Text(it, Modifier.padding(top = 4.dp),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Spacer(Modifier.height(16.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    val isSaved = video.id in savedVideoIds
                                    OutlinedButton(
                                        onClick = {
                                            scope.launch {
                                                runCatching {
                                                    if (isSaved) vidxlyDao.removeSavedVideo(video.id)
                                                    else vidxlyDao.saveVideo(
                                                        SavedVideoEntity(video.id, video.title, video.url, System.currentTimeMillis())
                                                    )
                                                }.onSuccess {
                                                    savedVideoMessage = if (isSaved) "Removed from your saved videos."
                                                        else "Saved to your library."
                                                }.onFailure {
                                                    savedVideoMessage = it.localizedMessage ?: "Library could not be updated."
                                                }
                                            }
                                        }, modifier = Modifier.weight(1f)
                                    ) { Text(if (isSaved) "Saved ✓" else "Save") }
                                    Box(Modifier.weight(1f)) {
                                        OutlinedButton(onClick = { playlistMenuExpanded = true }, modifier = Modifier.fillMaxWidth()) {
                                            Text("Playlist")
                                        }
                                        DropdownMenu(expanded = playlistMenuExpanded, onDismissRequest = { playlistMenuExpanded = false }) {
                                            if (playlists.isEmpty()) {
                                                DropdownMenuItem(text = { Text("Create Watch Later") }, onClick = {
                                                    playlistMenuExpanded = false
                                                    scope.launch {
                                                        val id = java.util.UUID.randomUUID().toString()
                                                        runCatching {
                                                            vidxlyDao.createPlaylistWithVideo(
                                                                PlaylistEntity(id, "Watch Later", System.currentTimeMillis()),
                                                                PlaylistVideoEntity(id, video.id, 0, video.title, video.url,
                                                                    video.thumbnailUrl, video.channelName, video.durationSeconds)
                                                            )
                                                        }.onSuccess {
                                                            playlistActionMessage = "Added to Watch Later."
                                                        }.onFailure {
                                                            playlistActionMessage = it.localizedMessage ?: "Watch Later could not be updated."
                                                        }
                                                    }
                                                })
                                            } else playlists.forEach { playlist ->
                                                DropdownMenuItem(text = { Text(playlist.title) }, onClick = {
                                                    playlistMenuExpanded = false
                                                    scope.launch {
                                                        runCatching {
                                                            val order = vidxlyDao.playlistVideoCount(playlist.playlistId)
                                                            vidxlyDao.addToPlaylistIfAbsent(PlaylistVideoEntity(playlist.playlistId,
                                                                video.id, order, video.title, video.url, video.thumbnailUrl,
                                                                video.channelName, video.durationSeconds))
                                                        }.onSuccess { rowId ->
                                                            playlistActionMessage = if (rowId == -1L) "Already in ${playlist.title}."
                                                                else "Added to ${playlist.title}."
                                                        }.onFailure {
                                                            playlistActionMessage = it.localizedMessage ?: "Playlist could not be updated."
                                                        }
                                                    }
                                                })
                                            }
                                        }
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                                type = "text/plain"
                                                putExtra(android.content.Intent.EXTRA_TEXT, video.url)
                                            }
                                            context.startActivity(android.content.Intent.createChooser(send, "Share video"))
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) { Text("Share") }
                                }
                                savedVideoMessage?.let {
                                    Text(it, style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                playlistActionMessage?.let {
                                    Text(it, style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Spacer(Modifier.height(18.dp))
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = MaterialTheme.shapes.large,
                                    color = MaterialTheme.colorScheme.surface
                                ) {
                                    Column(Modifier.padding(14.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Column(Modifier.weight(1f)) {
                                                Text("Up next", style = MaterialTheme.typography.titleMedium)
                                                Text("${playQueue.size} queued videos",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                            TextButton(onClick = { queueExpanded = !queueExpanded },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) {
                                                Text(if (queueExpanded) "Hide" else "Queue")
                                            }
                                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                Text("Autoplay", style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                Switch(checked = autoplayEnabled, onCheckedChange = { enabled ->
                                                    scope.launch { PlaybackPreferences.setAutoplayEnabled(context, enabled) }
                                                })
                                            }
                                        }
                                        if (queueExpanded) {
                                        if (!queueLoaded && queueLoadError == null) {
                                            Text(
                                                "Restoring your saved queue…",
                                                Modifier.padding(top = 10.dp),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        queueLoadError?.let { message ->
                                            Text(
                                                "Saved queue unavailable: $message",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.error
                                            )
                                            OutlinedButton(
                                                onClick = { queueLoadAttempt += 1 },
                                                modifier = Modifier.fillMaxWidth()
                                            ) { Text("Retry queue restore") }
                                        }
                                        queueSaveError?.let { message ->
                                            Text(
                                                "Queue save failed: $message",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.error
                                            )
                                            OutlinedButton(
                                                onClick = { queuePersistAttempt += 1 },
                                                modifier = Modifier.fillMaxWidth()
                                            ) { Text("Retry saving queue") }
                                        }
                                        queueMessage?.let {
                                            Text(it, style = MaterialTheme.typography.bodySmall,
                                                color = if (it.startsWith("Queue changes could not be saved")) MaterialTheme.colorScheme.error
                                                else MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        if (queueLoaded && playQueue.isEmpty()) {
                                            Text("Your queue is clear. Add videos from search or recommendations.",
                                                Modifier.padding(top = 10.dp),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        } else if (queueLoaded) {
                                            playQueue.forEachIndexed { index, queued ->
                                                Row(
                                                    Modifier.fillMaxWidth().padding(top = 10.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    Thumbnail(queued.thumbnailUrl, Modifier.width(104.dp).clickable { playQueuedAt(index) })
                                                    Column(Modifier.weight(1f).clickable { playQueuedAt(index) }) {
                                                        Text(queued.title, style = MaterialTheme.typography.bodyMedium, maxLines = 2)
                                                        Text(queued.channelName ?: "Unknown channel",
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                    }
                                                    Column(horizontalAlignment = Alignment.End) {
                                                        TextButton(enabled = index > 0, onClick = { moveQueuedToNext(index) }) {
                                                            Text("Play next")
                                                        }
                                                        TextButton(enabled = index > 0, onClick = {
                                                            playQueue = playQueue.toMutableList().apply {
                                                                val moved = removeAt(index); add(index - 1, moved)
                                                            }
                                                        }) { Text("↑") }
                                                        TextButton(enabled = index < playQueue.lastIndex, onClick = {
                                                            playQueue = playQueue.toMutableList().apply {
                                                                val moved = removeAt(index); add(index + 1, moved)
                                                            }
                                                        }) { Text("↓") }
                                                        TextButton(onClick = {
                                                            playQueue = playQueue.filterIndexed { itemIndex, _ -> itemIndex != index }
                                                        }) { Text("Remove") }
                                                    }
                                                }
                                            }
                                        }
                                        }
                                    }
                                }
                                Spacer(Modifier.height(18.dp))
                                if (relatedVideos.isNotEmpty()) {
                                    Text("Recommended for this video", style = MaterialTheme.typography.titleMedium)
                                    relatedVideos.forEach { suggestion ->
                                        Row(
                                            Modifier.fillMaxWidth().padding(vertical = 7.dp),
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Thumbnail(suggestion.thumbnailUrl, Modifier.width(132.dp).clickable { playFromList(suggestion, listOfNotNull(selectedVideo) + relatedVideos) })
                                            Column(Modifier.weight(1f).clickable { playFromList(suggestion, listOfNotNull(selectedVideo) + relatedVideos) }) {
                                                Text(suggestion.title, style = MaterialTheme.typography.titleSmall, maxLines = 2)
                                                Text(suggestion.channelName ?: "Recommended video",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                TextButton(onClick = { enqueueVideo(suggestion) }) { Text("Add to queue") }
                                            }
                                        }
                                    }
                                }
                                Text("More from this channel", style = MaterialTheme.typography.titleMedium)
                                when {
                                    channelFeedLoading -> Text("Loading recent uploads…",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    channelVideos.isNotEmpty() -> channelVideos.forEach { suggestion ->
                                        Row(
                                            Modifier.fillMaxWidth().padding(vertical = 7.dp),
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Thumbnail(suggestion.thumbnailUrl, Modifier.width(132.dp).clickable { playFromList(suggestion, channelVideos) })
                                            Column(Modifier.weight(1f).clickable { playFromList(suggestion, channelVideos) }) {
                                                Text(suggestion.title, style = MaterialTheme.typography.titleSmall, maxLines = 2)
                                                Text(suggestion.channelName ?: video.channelName ?: "Channel upload",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                TextButton(onClick = { enqueueVideo(suggestion) }) { Text("Add to queue") }
                                            }
                                        }
                                    }
                                    video.channelId == null -> Text("This result did not include a public channel ID, so channel suggestions are unavailable.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    else -> Text("No recent public uploads were returned by this channel's RSS feed.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
                else -> Box(Modifier.fillMaxSize().padding(padding)) {
                    if (searchOpen && selectedPlaylist != null) {
                        PlaylistContent(
                            Modifier.fillMaxSize().padding(bottom = if (selectedVideo != null) 76.dp else 0.dp),
                            selectedPlaylist!!,
                            playlistPage?.videos.orEmpty(),
                            playlistLoading,
                            playlistLoadingMore,
                            playlistPage?.continuation != null,
                            playlistError,
                            onBack = {
                                selectedPlaylist = null
                                playlistPage = null
                                playlistError = null
                            },
                            onVideoClick = { playFromList(it, playlistPage?.videos.orEmpty()) },
                            onQueueClick = ::enqueueVideo,
                            onLoadMore = ::loadMorePlaylist
                        )
                    } else if (browsingChannel != null) {
                        ChannelBrowseContent(
                            Modifier.fillMaxSize().padding(bottom = if (selectedVideo != null) 76.dp else 0.dp),
                            browsingChannel!!, browsingChannelVideos, browsingChannelLoading, browsingChannelError,
                            profile = browsingChannelProfile,
                            selectedTab = browsingChannelTab,
                            playlists = browsingChannelPlaylists,
                            canLoadMore = browsingChannelContinuation != null,
                            loadingMore = browsingChannelLoadingMore,
                            onBack = {
                                browsingChannel = null; browsingChannelProfile = null; browsingChannelTab = null
                                browsingChannelVideos = emptyList(); browsingChannelPlaylists = emptyList()
                                browsingChannelContinuation = null; browsingChannelError = null
                            },
                            onVideoClick = { playFromList(it, browsingChannelVideos) },
                            onQueueClick = ::enqueueVideo,
                            onTabSelect = ::selectChannelTab,
                            onLoadMore = ::loadMoreChannelTab,
                            onPlaylistClick = ::openPlaylist,
                            isSubscribed = browsingChannel!!.id in subscribedChannelIds,
                            onToggleSubscription = { toggleSubscription(browsingChannel!!) }
                        )
                    } else if (searchOpen) {
                        SearchContent(
                            Modifier.fillMaxSize().padding(bottom = if (selectedVideo != null) 76.dp else 0.dp),
                            query, { query = it }, ::submitSearch, loading, results, playlistResults, channelResults,
                            error, searchNotice, hasSearched, playQueue.size, queueMessage,
                            { openVideo(it) }, ::enqueueVideo, ::openPlaylist, ::openChannel,
                            searchContinuation != null, loadingMoreSearch, ::loadMoreSearch,
                            playlistSearchContinuation != null, loadingMorePlaylistSearch, ::loadMorePlaylistSearch,
                            channelSearchContinuation != null, loadingMoreChannelSearch, ::loadMoreChannelSearch
                        )
                    } else {
                        Column(Modifier.fillMaxSize().padding(bottom = if (selectedVideo != null) 76.dp else 0.dp)) {
                            when (destination) {
                                Destination.HOME -> HomeScreen(
                                    dao = vidxlyDao,
                                    onVideo = { video, items -> playFromList(video, items) },
                                    onSearch = { topic -> query = topic; searchOpen = true },
                                    onOpenSubscriptions = { destination = Destination.SUBSCRIPTIONS }
                                )
                                Destination.EXPLORE -> ExploreScreen(
                                    onSearch = { topic -> query = topic; searchOpen = true },
                                    onVideo = { video, items -> playFromList(video, items) }
                                )
                                Destination.SUBSCRIPTIONS -> SubscriptionsScreen(vidxlyDao) { video, items -> playFromList(video, items) }
                                Destination.LIBRARY -> LibraryScreen(vidxlyDao) { video, items -> playFromList(video, items) }

                            }
                        }
                    }
                    if (selectedVideo != null && !playerExpanded && !inPipMode) {
                        val miniVideo = selectedVideo!!
                        key(surfaceRebindVersion) {
                            VidxlyHorizonCapsule(
                                mediaId = miniVideo.id,
                                title = miniVideo.title,
                                subtitle = miniVideo.channelName,
                                onExpand = { livePositionMs, wasPlaying ->
                                    // Reopen the existing service session at its live playhead.
                                    resumePositionMs = livePositionMs.coerceAtLeast(0L)
                                    currentPlaybackPositionMs = resumePositionMs
                                    attachToExistingSession = true
                                    onPlaybackPlayingChanged(wasPlaying)
                                    playerExpanded = true
                                },
                                onSearch = { contextQuery ->
                                    query = contextQuery
                                    activeSearchQuery = contextQuery
                                    hasSearched = false
                                    searchOpen = true
                                },
                                onMorph = { center -> switchExperience(center) },
                                onClose = ::closePlayer
                            )
                        }
                    }
                }
            }
        }
            }
        }
            QuantumMorphOverlay(
                trigger = morphTrigger,
                from = morphOrigin,
                center = morphCenter,
                refractionShader = morphRefractionShader,
                onFinished = { morphRefractionActive = false }
            )
        }
    }
}

@Composable
private fun SearchContent(
    modifier: Modifier,
    query: String,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    loading: Boolean,
    results: List<Video>,
    playlists: List<YouTubePlaylistSummary>,
    channels: List<YouTubeChannelSummary>,
    error: String?,
    notice: String?,
    hasSearched: Boolean,
    queueCount: Int,
    queueMessage: String?,
    onVideoClick: (Video) -> Unit,
    onQueueClick: (Video) -> Unit,
    onPlaylistClick: (YouTubePlaylistSummary) -> Unit,
    onChannelClick: (YouTubeChannelSummary) -> Unit,
    canLoadMoreVideos: Boolean,
    loadingMoreVideos: Boolean,
    onLoadMoreVideos: () -> Unit,
    canLoadMorePlaylists: Boolean,
    loadingMorePlaylists: Boolean,
    onLoadMorePlaylists: () -> Unit,
    canLoadMoreChannels: Boolean,
    loadingMoreChannels: Boolean,
    onLoadMoreChannels: () -> Unit
) {
    Column(modifier.padding(horizontal = 16.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Search YouTube") },
            placeholder = { Text("Videos, channels and playlists") },
            singleLine = true,
            enabled = !loading,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSearch() }),
            trailingIcon = {
                IconButton(onClick = onSearch, enabled = query.isNotBlank() && !loading) {
                    Icon(Icons.Default.Search, contentDescription = "Submit search")
                }
            }
        )
        if (query.isNotBlank() && !hasSearched && !loading) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                listOf("$query official", "$query latest", "$query playlist").distinct().forEach { suggestion ->
                    TextButton(onClick = { onQueryChange(suggestion) }, modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Search, contentDescription = null)
                            Spacer(Modifier.width(12.dp))
                            Text(suggestion)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        if (queueCount > 0 || queueMessage != null) {
            Text("Queue · $queueCount${queueMessage?.let { " — $it" } ?: ""}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        notice?.let {
            Text(it, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        when {
            loading -> Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(12.dp))
                    Text("Searching YouTube…")
                }
            }
            error != null -> {
                Text("Search couldn't be completed", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.error)
                Spacer(Modifier.height(6.dp))
                Text(error, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(12.dp))
                Button(onClick = onSearch, enabled = query.isNotBlank()) { Text("Try again") }
            }
            results.isNotEmpty() || playlists.isNotEmpty() || channels.isNotEmpty() -> {
                LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 16.dp)) {
                    if (results.isNotEmpty()) {
                        item { Text("VIDEOS · ${results.size}", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        items(results, key = { "video:${it.id}" }) { video ->
                            SearchResultCard(video, onClick = { onVideoClick(video) }, onQueue = { onQueueClick(video) })
                        }
                        if (canLoadMoreVideos) {
                            item {
                                OutlinedButton(onClick = onLoadMoreVideos, enabled = !loadingMoreVideos, modifier = Modifier.fillMaxWidth()) {
                                    if (loadingMoreVideos) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                                    else Text("Load more videos")
                                }
                            }
                        }
                    }
                    if (playlists.isNotEmpty()) {
                        item { Text("PLAYLISTS · ${playlists.size}", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        items(playlists, key = { "playlist:${it.id}" }) { playlist ->
                            PlaylistSearchCard(playlist) { onPlaylistClick(playlist) }
                        }
                        if (canLoadMorePlaylists) {
                            item {
                                OutlinedButton(onClick = onLoadMorePlaylists, enabled = !loadingMorePlaylists, modifier = Modifier.fillMaxWidth()) {
                                    if (loadingMorePlaylists) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                                    else Text("More playlists")
                                }
                            }
                        }
                    }
                    if (channels.isNotEmpty()) {
                        item { Text("CHANNELS · ${channels.size}", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        items(channels, key = { "channel:${it.id}" }) { channel ->
                            ChannelSearchCard(channel) { onChannelClick(channel) }
                        }
                        if (canLoadMoreChannels) {
                            item {
                                OutlinedButton(onClick = onLoadMoreChannels, enabled = !loadingMoreChannels, modifier = Modifier.fillMaxWidth()) {
                                    if (loadingMoreChannels) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                                    else Text("More channels")
                                }
                            }
                        }
                    }
                }
            }
            hasSearched -> {
                Text("No results found", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Text("Try a different search phrase.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            else -> Text("Find videos, creators and playlists.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ChannelSearchCard(channel: YouTubeChannelSummary, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = MaterialTheme.shapes.large
    ) {
        Row(
            Modifier.fillMaxWidth().padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                Modifier.size(64.dp),
                shape = androidx.compose.foundation.shape.CircleShape,
                color = MaterialTheme.colorScheme.surfaceVariant
            ) {
                Thumbnail(channel.thumbnailUrl, Modifier.fillMaxSize())
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(channel.name + if (channel.verified) " ✓" else "",
                    style = MaterialTheme.typography.titleSmall, maxLines = 2)
                Text(
                    listOfNotNull(
                        channel.subscriberCount?.let { "${formatCount(it)} subscribers" },
                        channel.videoCount?.let { "${formatCount(it)} videos" }
                    ).joinToString(" · ").ifBlank { "YouTube channel · View latest uploads" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
            Text("OPEN", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun ChannelBrowseContent(
    modifier: Modifier,
    channel: YouTubeChannelSummary,
    videos: List<Video>,
    loading: Boolean,
    error: String?,
    profile: YouTubeChannelProfile?,
    selectedTab: YouTubeChannelTab?,
    playlists: List<YouTubePlaylistSummary>,
    canLoadMore: Boolean,
    loadingMore: Boolean,
    onBack: () -> Unit,
    onVideoClick: (Video) -> Unit,
    onQueueClick: (Video) -> Unit,
    onTabSelect: (YouTubeChannelTab) -> Unit,
    onLoadMore: () -> Unit,
    onPlaylistClick: (YouTubePlaylistSummary) -> Unit,
    isSubscribed: Boolean,
    onToggleSubscription: () -> Unit
) {
    Column(modifier.padding(horizontal = 16.dp)) {
        TextButton(onClick = onBack) { Text("Back to search") }
        profile?.bannerUrl?.let { Thumbnail(it, Modifier.fillMaxWidth()) }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Surface(
                Modifier.size(64.dp),
                shape = androidx.compose.foundation.shape.CircleShape,
                color = MaterialTheme.colorScheme.surfaceVariant
            ) { Thumbnail(profile?.avatarUrl ?: channel.thumbnailUrl, Modifier.fillMaxSize()) }
            Column(Modifier.weight(1f)) {
                Text(channel.name + if (channel.verified) " ✓" else "", style = MaterialTheme.typography.titleLarge)
                Text(
                    listOfNotNull(
                        channel.subscriberCount?.let { "${formatCount(it)} subscribers" },
                        channel.videoCount?.let { "${formatCount(it)} videos" }
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        profile?.description?.takeIf { it.isNotBlank() }?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, maxLines = 5,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        OutlinedButton(onClick = onToggleSubscription, modifier = Modifier.fillMaxWidth()) {
            Text(if (isSubscribed) "Unsubscribe" else "Subscribe")
        }
        if (!profile?.tabs.isNullOrEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 8.dp)) {
                items(profile!!.tabs, key = { it.id }) { tab ->
                    FilterChip(
                        selected = selectedTab?.id == tab.id,
                        onClick = { onTabSelect(tab) },
                        label = { Text(tab.label) }
                    )
                }
            }
        }
        when {
            loading -> Box(Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            selectedTab?.id == "about" -> Text(
                profile?.description?.ifBlank { "No public channel description is available." }
                    ?: "No public channel description is available.",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            selectedTab?.id == "community" -> Text(
                "Community posts are not currently exposed by the available public extractor.",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            error != null && videos.isEmpty() && playlists.isEmpty() ->
                Text(error, color = MaterialTheme.colorScheme.error)
            videos.isEmpty() && playlists.isEmpty() ->
                Text("No public items were returned for this channel tab.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            else -> {
                LazyColumn(
                    Modifier.fillMaxWidth().weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    if (videos.isNotEmpty()) {
                        item { Text("Videos", style = MaterialTheme.typography.titleMedium) }
                        items(videos, key = { "channel-video:${it.id}" }) { video ->
                            SearchResultCard(video, onClick = { onVideoClick(video) }, onQueue = { onQueueClick(video) })
                        }
                    }
                    if (playlists.isNotEmpty()) {
                        item { Text("Playlists", style = MaterialTheme.typography.titleMedium) }
                        items(playlists, key = { "channel-playlist:${it.id}" }) { playlist ->
                            PlaylistSearchCard(playlist) { onPlaylistClick(playlist) }
                        }
                    }
                    if (canLoadMore) {
                        item {
                            OutlinedButton(onClick = onLoadMore, enabled = !loadingMore, modifier = Modifier.fillMaxWidth()) {
                                if (loadingMore) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                                else Text("Load more")
                            }
                        }
                    }
                    if (error != null) item { Text(error, color = MaterialTheme.colorScheme.error) }
                }
            }
        }
    }
}

@Composable
private fun PlaylistSearchCard(playlist: YouTubePlaylistSummary, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = MaterialTheme.shapes.large
    ) {
        Row(
            Modifier.fillMaxWidth().padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.width(112.dp).height(72.dp)) {
                Thumbnail(url = playlist.thumbnailUrl)
                Surface(
                    Modifier.align(Alignment.BottomEnd).padding(4.dp),
                    color = Color.Black.copy(alpha = 0.82f),
                    shape = MaterialTheme.shapes.extraSmall
                ) {
                    Text("PLAYLIST", Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                        color = Color.White, style = MaterialTheme.typography.labelSmall)
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(playlist.title, style = MaterialTheme.typography.titleSmall, maxLines = 2)
                Text(
                    listOfNotNull(playlist.channelName, playlist.videoCount?.let { "$it videos" }).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun PlaylistContent(
    modifier: Modifier,
    playlist: YouTubePlaylistSummary,
    videos: List<Video>,
    loading: Boolean,
    loadingMore: Boolean,
    canLoadMore: Boolean,
    error: String?,
    onBack: () -> Unit,
    onVideoClick: (Video) -> Unit,
    onQueueClick: (Video) -> Unit,
    onLoadMore: () -> Unit
) {
    Column(modifier.padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("Back to search") }
            Spacer(Modifier.weight(1f))
            Text(playlist.videoCount?.let { "$it videos" } ?: "Playlist",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(playlist.title, style = MaterialTheme.typography.titleLarge, maxLines = 2)
        playlist.channelName?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(10.dp))
        when {
            loading -> Box(Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            error != null && videos.isEmpty() -> Text(error, color = MaterialTheme.colorScheme.error)
            videos.isEmpty() -> Text("This playlist has no available videos.")
            else -> LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 16.dp)) {
                items(videos, key = { it.id }) { video ->
                    SearchResultCard(video, onClick = { onVideoClick(video) }, onQueue = { onQueueClick(video) })
                }
                if (canLoadMore) {
                    item {
                        OutlinedButton(onClick = onLoadMore, enabled = !loadingMore, modifier = Modifier.fillMaxWidth()) {
                            if (loadingMore) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                            else Text("Load more videos")
                        }
                    }
                }
                if (error != null) item { Text(error, color = MaterialTheme.colorScheme.error) }
            }
        }
    }
}

@Composable
private fun SearchResultCard(video: Video, onClick: () -> Unit, onQueue: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = MaterialTheme.shapes.large
    ) {
        Row(
            Modifier.fillMaxWidth().padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Box(Modifier.width(144.dp)) {
                Thumbnail(url = video.thumbnailUrl)
                video.durationSeconds?.takeIf { it > 0 }?.let {
                    Surface(
                        modifier = Modifier.align(Alignment.BottomEnd).padding(5.dp),
                        color = Color.Black.copy(alpha = 0.82f),
                        shape = MaterialTheme.shapes.extraSmall
                    ) {
                        Text(formatDuration(it), modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                            color = Color.White, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(video.title, style = MaterialTheme.typography.titleSmall, maxLines = 3)
                Text(video.channelName ?: "Unknown channel",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                val details = buildList {
                    video.viewCount?.takeIf { it >= 0 }?.let { add("${formatCount(it)} views") }
                    video.durationSeconds?.takeIf { it >= 0 }?.let { add(formatDuration(it)) }
                }
                if (details.isNotEmpty()) Text(details.distinct().joinToString(" • "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = onQueue) { Text("Add to queue") }
            }
        }
    }
}

private object ThumbnailMemoryCache : LruCache<String, Bitmap>(16 * 1024) {
    override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
}

@Composable
private fun Thumbnail(url: String?, modifier: Modifier = Modifier) {
    val bitmap by produceState<Bitmap?>(initialValue = null, key1 = url) {
        value = url?.let { ThumbnailMemoryCache.get(it) }
        if (value == null && !url.isNullOrBlank() &&
            (url.startsWith("https://") || url.startsWith("http://"))) {
            val candidates = buildList {
                // Extractor thumbnails often arrive as hqdefault/mqdefault. Prefer
                // YouTube's larger standard variants, while retaining the source as
                // a fallback because maxresdefault is not published for every video.
                val videoId = if (url.contains("ytimg.com")) {
                    Regex("/vi(?:_webp)?/([^/?]+)/").find(url)?.groupValues?.getOrNull(1)
                } else null
                if (!videoId.isNullOrBlank()) {
                    add("https://i.ytimg.com/vi/$videoId/maxresdefault.jpg")
                    add("https://i.ytimg.com/vi/$videoId/sddefault.jpg")
                    add("https://i.ytimg.com/vi/$videoId/hqdefault.jpg")
                    add("https://i.ytimg.com/vi/$videoId/mqdefault.jpg")
                    add("https://i.ytimg.com/vi/$videoId/default.jpg")
                }
                add(url)
            }.distinct()
            val loaded = withContext(Dispatchers.IO) {
                for (candidate in candidates) {
                    var connection: HttpURLConnection? = null
                    val decoded = try {
                        connection = (URL(candidate).openConnection() as HttpURLConnection).apply {
                            connectTimeout = 5000
                            readTimeout = 7000
                            instanceFollowRedirects = true
                            setRequestProperty("User-Agent", "SrotInfinity/3.0 Android")
                            setRequestProperty("Referer", "https://www.youtube.com/")
                        }
                        if (connection.responseCode !in 200..299 ||
                            connection.contentLengthLong > 6L * 1024L * 1024L) null
                        else connection.inputStream.use { BitmapFactory.decodeStream(it) }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        null
                    } finally {
                        connection?.disconnect()
                    }
                    // YouTube may return a tiny placeholder with HTTP 200 when
                    // maxresdefault is unavailable; continue to the next real variant.
                    if (decoded != null && decoded.width >= 320 && decoded.height >= 180) {
                        return@withContext decoded
                    }
                }
                null
            }
            if (loaded != null) {
                ThumbnailMemoryCache.put(url, loaded)
                value = loaded
            }
        }
    }
    Box(
        modifier.fillMaxWidth().aspectRatio(16f / 9f),
        contentAlignment = Alignment.Center
    ) {
        if (bitmap != null) {
            Image(bitmap!!.asImageBitmap(), contentDescription = "Video thumbnail",
                modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surfaceVariant) {
                Box(contentAlignment = Alignment.Center) { Text("SROT × INFINITY", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
    }
}

private fun Modifier.collapseOnDownSwipe(mediaId: String, onCollapse: (Boolean) -> Unit): Modifier =
    pointerInput(mediaId) {
        var dragX = 0f
        var dragY = 0f
        detectDragGestures(
            onDrag = { change, amount ->
                change.consume()
                dragX += amount.x
                dragY += amount.y
            },
            onDragEnd = {
                if (dragY > 90f) onCollapse(dragX < 0f)
                dragX = 0f
                dragY = 0f
            },
            onDragCancel = {
                dragX = 0f
                dragY = 0f
            }
        )
    }


@androidx.annotation.OptIn(markerClass = [UnstableApi::class])
@Composable
private fun VidxlyHorizonCapsule(
    mediaId: String,
    title: String,
    subtitle: String?,
    onExpand: (positionMs: Long, wasPlaying: Boolean) -> Unit,
    onSearch: (String) -> Unit,
    onMorph: (Offset) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    var controller by remember(mediaId) { mutableStateOf<MediaController?>(null) }
    DisposableEffect(mediaId) {
        val token = SessionToken(context.applicationContext,
            ComponentName(context.applicationContext, VidXtubePlaybackService::class.java))
        val future = MediaController.Builder(context.applicationContext, token).buildAsync()
        future.addListener({
            runCatching { controller = future.get() }
        }, java.util.concurrent.Executor { command -> Handler(Looper.getMainLooper()).post(command) })
        onDispose { MediaController.releaseFuture(future) }
    }
    val active = controller
    if (active != null) {
        HorizonCapsule(
            player = active,
            title = title,
            subtitle = subtitle.orEmpty(),
            organLabel = "VIDXLY · CINEMA",
            accent = Color(0xFF53D8F2),
            onExpand = { onExpand(active.currentPosition.coerceAtLeast(0L), active.playWhenReady) },
            onSearch = onSearch,
            onMorph = onMorph,
            onClose = onClose,
            modifier = Modifier.padding(horizontal = 12.dp).navigationBarsPadding().padding(bottom = 16.dp)
        )
    }
}

private fun streamPrimaryLabel(stream: StreamVariant): String {
    if (stream.isAudioOnly) return "Audio only"
    val height = stream.height
    return StreamVariantSelector.standardQualityLabel(height)
        ?: if (stream.deliveryType == app.vidxtube.core.model.DeliveryType.HLS) "Auto · HLS" else "Auto · DASH"
}

private fun streamDetailLabel(stream: StreamVariant): String = buildList {
    if (stream.isAudioOnly) {
        stream.bitrate?.takeIf { it > 0L }?.let { add("${(it / 1000L).coerceAtLeast(1L)} kbps") }
        stream.codec?.takeIf { it.isNotBlank() }?.let { add(it.substringBefore('.')) }
    } else {
        stream.frameRate?.takeIf { it > 0 }?.let { add("${it} fps") }
        when (stream.deliveryType) {
            app.vidxtube.core.model.DeliveryType.DASH -> add("DASH")
            app.vidxtube.core.model.DeliveryType.HLS -> add("HLS")
            app.vidxtube.core.model.DeliveryType.DASH_MERGED -> add("Merged A/V")
            else -> add("Progressive")
        }
        if (stream.requiresAudioMerge) add("Separate audio")
        stream.codec?.takeIf { it.isNotBlank() }?.let { add(it.substringBefore('.')) }
    }
}.joinToString(" · ").ifBlank { if (stream.isAudioOnly) "Audio stream" else "Standard playback" }

private fun streamLabel(stream: StreamVariant): String =
    listOf(streamPrimaryLabel(stream), streamDetailLabel(stream))
        .filter { it.isNotBlank() }.joinToString(" · ")

private fun formatPlayerTime(positionMs: Long): String {
    val total = (positionMs.coerceAtLeast(0L) / 1000L)
    val hours = total / 3600L
    val minutes = (total % 3600L) / 60L
    val seconds = total % 60L
    return if (hours > 0L) String.format(java.util.Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    else String.format(java.util.Locale.US, "%d:%02d", minutes, seconds)
}

private object StoryboardSheetCache : LruCache<String, Bitmap>(12 * 1024) {
    override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
}

@Composable
private fun ScrubThumbnailPreview(storyboard: StoryboardPreview, positionMs: Long, mediaId: String) {
    val bounds = storyboard.frameBoundsAt(positionMs)
    val sheetUrl = bounds?.let { storyboard.urls.getOrNull(it.sheetIndex) }
    val sheet by produceState<Bitmap?>(initialValue = null, key1 = mediaId, key2 = sheetUrl) {
        value = sheetUrl?.let { StoryboardSheetCache.get(it) }
        if (value == null && !sheetUrl.isNullOrBlank() &&
            (sheetUrl.startsWith("https://") || sheetUrl.startsWith("http://"))) {
            val loaded = withContext(Dispatchers.IO) {
                var connection: HttpURLConnection? = null
                try {
                    connection = (URL(sheetUrl).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 5_000
                        readTimeout = 7_000
                        instanceFollowRedirects = true
                        setRequestProperty("User-Agent", "SrotInfinity/3.0 Android")
                        setRequestProperty("Referer", "https://www.youtube.com/")
                    }
                    if (connection.responseCode !in 200..299 ||
                        connection.contentLengthLong > 8L * 1024L * 1024L) null
                    else connection.inputStream.use { BitmapFactory.decodeStream(it) }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    null
                } finally {
                    connection?.disconnect()
                }
            }
            if (loaded != null && sheetUrl != null) {
                StoryboardSheetCache.put(sheetUrl, loaded)
                value = loaded
            }
        }
    }
    val loadedSheet = sheet
    val bitmap = remember(loadedSheet, bounds) {
        if (loadedSheet == null || bounds == null || bounds.left < 0 || bounds.top < 0 ||
            bounds.right > loadedSheet.width || bounds.bottom > loadedSheet.height ||
            bounds.right <= bounds.left || bounds.bottom <= bounds.top) null
        else runCatching {
            Bitmap.createBitmap(loadedSheet, bounds.left, bounds.top,
                bounds.right - bounds.left, bounds.bottom - bounds.top)
        }.getOrNull()
    }
    if (bitmap != null) {
        Surface(
            color = Color(0xF0181A20),
            shape = MaterialTheme.shapes.medium,
            shadowElevation = 8.dp
        ) {
            Column(Modifier.width(144.dp).padding(5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Image(bitmap.asImageBitmap(), contentDescription = "Video frame preview",
                    modifier = Modifier.fillMaxWidth().height(78.dp), contentScale = ContentScale.Fit)
                Text(formatPlayerTime(positionMs), color = Color.White,
                    style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@androidx.media3.common.util.UnstableApi
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun PlayerSurface(
    streamUrl: String,
    audioUrl: String?,
    videoMimeType: String?,
    title: String,
    mediaId: String,
    startPositionMs: Long,
    videoHeaders: Map<String, String>,
    audioHeaders: Map<String, String>,
    captions: List<CaptionTrack>,
    streamVariants: List<StreamVariant>,
    selectedStreamIndex: Int,
    canPrevious: Boolean,
    canNext: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSelectStream: (Int, Long, Boolean) -> Unit,
    sponsorBlockEnabled: Boolean,
    sponsorCategories: Set<String>,
    onSponsorBlockEnabledChange: (Boolean) -> Unit,
    onSponsorCategoriesChange: (Set<String>) -> Unit,
    sponsorSegments: List<SponsorSegment>,
    sponsorVoteStatus: String?,
    branding: DeArrowBranding?,
    communityApi: CommunityApi,
    onBrandingRefresh: (DeArrowBranding?) -> Unit,
    onSponsorSegmentsRefresh: (List<SponsorSegment>) -> Unit,
    onVoteSponsorSegment: (SponsorSegment, Boolean) -> Unit,
    chapters: List<StreamChapter>,
    storyboard: StoryboardPreview?,
    artist: String?,
    artworkUri: String?,
    audioOnlyMode: Boolean,
    startPlayback: Boolean,
    onPlayingChanged: (Boolean) -> Unit,
    onProgress: (Long, Long) -> Unit,
    onEnded: () -> Unit,
    onRetry: () -> Unit,
    onRecoverableStreamError: (Long) -> Boolean,
    onCollapse: (Boolean) -> Unit,
    onPopOut: () -> Unit,
    onDismiss: () -> Unit,
    inPipMode: Boolean,
    fullScreen: Boolean,
    onToggleFullscreen: (Boolean) -> Unit,
    onControllerChanged: (MediaController?) -> Unit,
    autoPipOnMorph: Boolean = false,
    onAutoPipOnMorphChange: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    // The controller listener outlives recompositions; read current callbacks.
    val latestOnPlayingChanged by rememberUpdatedState(onPlayingChanged)
    val latestOnProgress by rememberUpdatedState(onProgress)
    val latestOnRecoverableStreamError by rememberUpdatedState(onRecoverableStreamError)
    var controller by remember(streamUrl, audioUrl) { mutableStateOf<MediaController?>(null) }
    var connectionError by remember(streamUrl, audioUrl) { mutableStateOf<String?>(null) }
    var isPlaying by remember(streamUrl, audioUrl) { mutableStateOf(false) }
    var positionMs by remember(streamUrl, audioUrl) { mutableLongStateOf(startPositionMs) }
    var durationMs by remember(streamUrl, audioUrl) { mutableLongStateOf(0L) }
    var scrubPosition by remember(streamUrl, audioUrl) { mutableFloatStateOf(0f) }
    var scrubbing by remember(streamUrl, audioUrl) { mutableStateOf(false) }
    var playerError by remember(streamUrl, audioUrl) { mutableStateOf<String?>(null) }
    var chapterMenuExpanded by remember { mutableStateOf(false) }
    var settingsSheetExpanded by remember { mutableStateOf(false) }
    var settingsTab by remember(mediaId) { mutableStateOf("Playback") }
    var sponsorCategoriesExpanded by remember(mediaId) { mutableStateOf(false) }
    val savedSubtitleTextScale by PlaybackPreferences.subtitleTextScale(context).collectAsState(initial = 0.0533f)
    val savedSubtitleHighContrast by PlaybackPreferences.subtitleHighContrast(context).collectAsState(initial = true)
    var subtitleTextScale by remember(mediaId, savedSubtitleTextScale) { mutableFloatStateOf(savedSubtitleTextScale) }
    var subtitleHighContrast by remember(mediaId, savedSubtitleHighContrast) { mutableStateOf(savedSubtitleHighContrast) }
    var subtitleView by remember(streamUrl, audioUrl) { mutableStateOf<SubtitleView?>(null) }
    val savedCaptionLanguage by PlaybackPreferences.captionLanguage(context).collectAsState(initial = "")
    val savedPlaybackSpeed by PlaybackPreferences.playbackSpeed(context).collectAsState(initial = 1f)
    val captionScope = rememberCoroutineScope()
    val captionOptions = remember(captions) { CaptionTrackSelector.options(captions) }
    var selectedCaptionLanguage by remember(streamUrl, audioUrl, captions, savedCaptionLanguage) {
        mutableStateOf(CaptionTrackSelector.initialLanguage(captions, savedCaptionLanguage))
    }
    var playbackSpeed by remember(streamUrl, audioUrl, savedPlaybackSpeed) { mutableFloatStateOf(savedPlaybackSpeed) }
    var seekIndicator by remember(mediaId) { mutableStateOf<String?>(null) }
    var controlsVisible by remember(mediaId) { mutableStateOf(true) }
    var holdSpeedActive by remember(streamUrl, audioUrl) { mutableStateOf(false) }
    var speedBeforeHold by remember(streamUrl, audioUrl) { mutableFloatStateOf(savedPlaybackSpeed) }

    LaunchedEffect(isPlaying, fullScreen, controlsVisible, settingsSheetExpanded) {
        if (isPlaying && controlsVisible && !settingsSheetExpanded) {
            delay(4_500L)
            controlsVisible = false
        } else if (!isPlaying) {
            controlsVisible = true
        }
    }

    DisposableEffect(streamUrl, audioUrl, videoMimeType, title, mediaId, startPositionMs, videoHeaders, audioHeaders, captions, artist, artworkUri, audioOnlyMode) {
        if (startPlayback) {
            PlaybackCommands.play(context.applicationContext, streamUrl, title, mediaId, audioUrl, startPositionMs, videoHeaders, audioHeaders, captions, artist, artworkUri, videoMimeType, audioOnlyMode)
        }
        val token = SessionToken(context.applicationContext,
            ComponentName(context.applicationContext, VidXtubePlaybackService::class.java))
        val future: ListenableFuture<MediaController> =
            MediaController.Builder(context.applicationContext, token).buildAsync()
        future.addListener({
            try {
                controller = future.get()
                onControllerChanged(controller)
            } catch (error: Exception) {
                connectionError = error.cause?.localizedMessage
                    ?: error.localizedMessage
                    ?: "Could not connect to the playback service."
            }
        }, java.util.concurrent.Executor { command ->
            Handler(Looper.getMainLooper()).post(command)
        })
        onDispose {
            onControllerChanged(null)
            MediaController.releaseFuture(future)
        }
    }

    LaunchedEffect(subtitleView, subtitleTextScale, subtitleHighContrast) {
        val view = subtitleView ?: return@LaunchedEffect
        view.setFractionalTextSize(subtitleTextScale)
        view.setStyle(if (subtitleHighContrast) CaptionStyleCompat(
            android.graphics.Color.WHITE,
            android.graphics.Color.argb(220, 0, 0, 0),
            android.graphics.Color.TRANSPARENT,
            CaptionStyleCompat.EDGE_TYPE_OUTLINE,
            android.graphics.Color.BLACK,
            android.graphics.Typeface.DEFAULT_BOLD
        ) else CaptionStyleCompat.DEFAULT)
    }

    val activeController = controller
    LaunchedEffect(activeController, savedPlaybackSpeed) {
        val active = activeController ?: return@LaunchedEffect
        if (active.playbackParameters.speed != savedPlaybackSpeed) active.setPlaybackSpeed(savedPlaybackSpeed)
    }
    LaunchedEffect(activeController, selectedCaptionLanguage, captions) {
        val active = activeController ?: return@LaunchedEffect
        val builder = active.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, selectedCaptionLanguage == null)
        selectedCaptionLanguage?.let(builder::setPreferredTextLanguage)
        active.trackSelectionParameters = builder.build()
    }
    DisposableEffect(activeController) {
        val listener = activeController?.let { active ->
            object : Player.Listener {
                override fun onIsPlayingChanged(playing: Boolean) {
                    isPlaying = playing
                    // Persist a fresh resume point when playback is paused or interrupted.
                    if (!playing) {
                        latestOnProgress(active.currentPosition.coerceAtLeast(0L),
                            active.duration.takeIf { it > 0L } ?: 0L)
                    }
                }
                override fun onPlaybackStateChanged(state: Int) {
                    durationMs = active.duration.takeIf { it > 0L } ?: 0L
                    if (state == Player.STATE_READY) playerError = null
                }
                override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                    PlaybackDiagnostics.record(PlaybackDiagnosticEvent.PLAYER_ERROR)
                    val recovered = StreamErrorClassifier.isRecoverable(error) &&
                        latestOnRecoverableStreamError(active.currentPosition.coerceAtLeast(0L))
                    if (recovered) PlaybackDiagnostics.record(PlaybackDiagnosticEvent.RECOVERY_REQUESTED)
                    if (!recovered) {
                        playerError = error.message?.takeIf { it.isNotBlank() }
                            ?: "Playback recovery failed. Try again or select a lower video quality."
                    }
                }
                override fun onPlaybackParametersChanged(playbackParameters: androidx.media3.common.PlaybackParameters) {
                    playbackSpeed = playbackParameters.speed
                }
            }.also { active.addListener(it) }
        }
        if (activeController != null) {
            isPlaying = activeController.isPlaying
            latestOnPlayingChanged(activeController.isPlaying)
            playbackSpeed = activeController.playbackParameters.speed
        }
        onDispose {
            if (listener != null) activeController?.removeListener(listener)
            // A surface/controller handoff can cancel the pointer stream without ACTION_UP.
            // Never leave the shared session stuck at the temporary hold speed.
            if (holdSpeedActive) {
                activeController?.setPlaybackSpeed(CinemaGesturePolicy.restoreSpeed(speedBeforeHold))
                holdSpeedActive = false
            }
            // Save the last position when the player surface leaves composition.
            activeController?.let { active ->
                latestOnProgress(active.currentPosition.coerceAtLeast(0L),
                    active.duration.takeIf { it > 0L } ?: 0L)
            }
        }
    }

    LaunchedEffect(activeController, mediaId, scrubbing) {
        val active = activeController ?: return@LaunchedEffect
        var progressSaveTicks = 0
        while (true) {
            val current = active.currentPosition.coerceAtLeast(0L)
            val total = active.duration.takeIf { it > 0L } ?: 0L
            positionMs = current
            durationMs = total
            if (!scrubbing && progressSaveTicks++ % 10 == 0) latestOnProgress(current, total)
            delay(500L)
        }
    }

    val total = durationMs.coerceAtLeast(0L)
    val displayedPosition = if (scrubbing) scrubPosition.toLong() else positionMs
    val validChapters = remember(chapters, total) {
        chapters.filter { CinemaGesturePolicy.chapterSeekTargetMs(it.startTimeSeconds, total) != null }
    }
    val activeChapterStartSeconds = remember(validChapters, displayedPosition, total) {
        CinemaGesturePolicy.activeChapterStart(
            validChapters.map { it.startTimeSeconds }, displayedPosition, total
        )
    }
    Box(
        (if (fullScreen) Modifier.fillMaxSize() else Modifier.fillMaxWidth().aspectRatio(16f / 9f))
            .background(Color.Black)
            .collapseOnDownSwipe(mediaId, onCollapse)
    ) {
        if (activeController != null) {
            AndroidView(
                factory = { viewContext ->
                    (LayoutInflater.from(viewContext).inflate(R.layout.player_view_texture, null, false) as PlayerView).apply {
                        player = activeController
                        useController = false
                        setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
                        setKeepContentOnPlayerReset(true)
                        // SurfaceView is the Media3-preferred video output and is
                        // composited independently by SurfaceFlinger during PiP resize.
                        setEnableComposeSurfaceSyncWorkaround(true)
                        setResizeMode(if (fullScreen && !inPipMode) androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_ZOOM else androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT)
                        setShutterBackgroundColor(android.graphics.Color.BLACK)
                        subtitleView = this.subtitleView
                        setOnClickListener { controlsVisible = !controlsVisible }
                        var activityContext: android.content.Context? = viewContext
                        while (activityContext !is android.app.Activity && activityContext is android.content.ContextWrapper) {
                            activityContext = activityContext.baseContext
                        }
                        val hostActivity = activityContext as? android.app.Activity
                        val audioManager = viewContext.getSystemService(android.content.Context.AUDIO_SERVICE) as android.media.AudioManager
                        var gestureStartX = 0f
                        var gestureStartY = 0f
                        var gestureStartBrightness = 0.5f
                        var gestureStartVolume = 0
                        var verticalGestureMode = 0 // 1 = brightness, 2 = volume
                        var verticalGestureConsumed = false
                        val touchSlop = android.view.ViewConfiguration.get(viewContext).scaledTouchSlop
                        val seekDetector = android.view.GestureDetector(
                            viewContext,
                            object : android.view.GestureDetector.SimpleOnGestureListener() {
                                override fun onDown(event: android.view.MotionEvent): Boolean = true
                                override fun onDoubleTap(event: android.view.MotionEvent): Boolean {
                                    val current = activeController.currentPosition.coerceAtLeast(0L)
                                    val duration = activeController.duration.takeIf { it > 0L }
                                    val rewind = event.x < width / 2f
                                    val target = if (rewind) current - 10_000L else current + 10_000L
                                    activeController.seekTo(target.coerceAtLeast(0L).let { value ->
                                        if (duration != null) value.coerceAtMost(duration) else value
                                    })
                                    seekIndicator = if (rewind) "−10 seconds" else "+10 seconds"
                                    return true
                                }
                                override fun onLongPress(event: android.view.MotionEvent) {
                                    if (verticalGestureConsumed || !activeController.isPlaying || holdSpeedActive) return
                                    speedBeforeHold = activeController.playbackParameters.speed
                                    activeController.setPlaybackSpeed(CinemaGesturePolicy.HOLD_WARP_SPEED)
                                    holdSpeedActive = true
                                    seekIndicator = "2× warp"
                                }
                            }
                        )
                        setOnTouchListener { playerView, event ->
                            when (event.actionMasked) {
                                android.view.MotionEvent.ACTION_DOWN -> {
                                    gestureStartX = event.x
                                    gestureStartY = event.y
                                    verticalGestureMode = 0
                                    verticalGestureConsumed = false
                                    gestureStartVolume = audioManager.getStreamVolume(android.media.AudioManager.STREAM_MUSIC)
                                    val windowBrightness = hostActivity?.window?.attributes?.screenBrightness ?: -1f
                                    gestureStartBrightness = if (windowBrightness >= 0f) windowBrightness else
                                        (android.provider.Settings.System.getInt(
                                            viewContext.contentResolver,
                                            android.provider.Settings.System.SCREEN_BRIGHTNESS, 128
                                        ) / 255f).coerceIn(0f, 1f)
                                }
                                android.view.MotionEvent.ACTION_MOVE -> {
                                    val dx = event.x - gestureStartX
                                    val dy = event.y - gestureStartY
                                    if (verticalGestureMode == 0) {
                                        verticalGestureMode = CinemaGesturePolicy.verticalGestureMode(
                                            gestureStartX, dx, dy, playerView.width.toFloat(), touchSlop.toFloat()
                                        )
                                    }
                                    if (verticalGestureMode != 0 && !verticalGestureConsumed) {
                                        verticalGestureConsumed = true
                                        if (holdSpeedActive) {
                                            activeController.setPlaybackSpeed(CinemaGesturePolicy.restoreSpeed(speedBeforeHold))
                                            holdSpeedActive = false
                                        }
                                    }
                                    if (verticalGestureMode != 0) {
                                        val maxVolume = audioManager.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                                        val level = CinemaGesturePolicy.adjustLevel(
                                            if (verticalGestureMode == 1) gestureStartBrightness else gestureStartVolume.toFloat() / maxVolume,
                                            dy, playerView.height.toFloat()
                                        )
                                        if (verticalGestureMode == 1) {
                                            (hostActivity as? MainActivity)?.applyCinemaGestureBrightness(level)
                                            seekIndicator = "Brightness " + (level * 100).toInt() + "%"
                                        } else {
                                            audioManager.setStreamVolume(android.media.AudioManager.STREAM_MUSIC,
                                                (level * maxVolume).toInt().coerceIn(0, maxVolume), 0)
                                            seekIndicator = "Volume " + (level * 100).toInt() + "%"
                                        }
                                    }
                                }
                                android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                                    if (holdSpeedActive) {
                                        activeController.setPlaybackSpeed(CinemaGesturePolicy.restoreSpeed(speedBeforeHold))
                                        holdSpeedActive = false
                                    }
                                    verticalGestureMode = 0
                                    verticalGestureConsumed = false
                                }
                            }
                            if (!verticalGestureConsumed) seekDetector.onTouchEvent(event)
                            false
                        }
                    }
                },
                update = { view ->
                    // Do not clear this controller when PiP starts. The dedicated PiP
                    // PlayerView takes over the same session's video output; clearing
                    // it here can clear the newly attached PiP surface as well.
                    if (view.player !== activeController) {
                        view.player = null
                        view.player = activeController
                    }
                    view.setEnableComposeSurfaceSyncWorkaround(true)
                    view.setResizeMode(if (fullScreen && !inPipMode) androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                        else androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT)
                    view.setOnClickListener { controlsVisible = !controlsVisible }
                },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                if (connectionError == null) CircularProgressIndicator()
                else Text(connectionError!!, color = MaterialTheme.colorScheme.error)
            }
        }

        LaunchedEffect(seekIndicator) {
            if (seekIndicator != null) {
                delay(850L)
                seekIndicator = null
            }
        }
        seekIndicator?.let { label ->
            Surface(
                modifier = Modifier.align(Alignment.Center),
                color = Color.Black.copy(alpha = 0.72f),
                shape = MaterialTheme.shapes.extraLarge
            ) {
                Text(
                    label,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium
                )
            }
        }

        AnimatedVisibility(
            visible = !inPipMode && controlsVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = MaterialTheme.shapes.extraLarge,
                    color = Color(0xB8141721)
                ) {
                    IconButton(onClick = { onToggleFullscreen(!fullScreen) }, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Default.Fullscreen,
                            contentDescription = if (fullScreen) "Exit fullscreen" else "Enter fullscreen",
                            tint = Color.White)
                    }
                }
                Surface(shape = androidx.compose.foundation.shape.CircleShape, color = Color(0xB8141721)) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close player", tint = Color.White)
                    }
                }
            }
        }

        playerError?.let { message ->
            Surface(
                modifier = Modifier.align(Alignment.Center).padding(20.dp),
                color = Color(0xF01A1C22),
                shape = MaterialTheme.shapes.extraLarge
            ) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Playback interrupted", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    Text(message, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.82f))
                    Button(onClick = onRetry) { Text("Retry stream") }
                }
            }
        }

        AnimatedVisibility(
            visible = !inPipMode && controlsVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            // Compact, video-first transport: a slim timeline plus one control row.
            // Chapter, caption and advanced playback options remain in the settings sheet.
            Surface(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 7.dp),
                shape = MaterialTheme.shapes.extraLarge,
                color = Color(0xE8141721),
                tonalElevation = 5.dp,
                shadowElevation = 7.dp
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Text(formatPlayerTime(displayedPosition), color = Color.White,
                            style = MaterialTheme.typography.labelSmall)
                        Box(Modifier.weight(1f).height(22.dp)) {
                            Slider(
                                value = if (total > 0L) (displayedPosition.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f,
                                onValueChange = { value -> scrubbing = true; scrubPosition = value * total.toFloat() },
                                onValueChangeFinished = {
                                    if (total > 0L) activeController?.seekTo(scrubPosition.toLong().coerceIn(0L, total))
                                    scrubbing = false
                                },
                                enabled = activeController != null && total > 0L,
                                modifier = Modifier.fillMaxWidth().height(22.dp),
                                colors = SliderDefaults.colors(
                                    thumbColor = Color(0xFFC5A7FF),
                                    activeTrackColor = Color(0xFFC5A7FF),
                                    inactiveTrackColor = Color.White.copy(alpha = 0.24f)
                                )
                            )
                            if (total > 0L && ((sponsorBlockEnabled && sponsorSegments.isNotEmpty()) || validChapters.isNotEmpty())) {
                                androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                                    val trackHeight = 4.dp.toPx()
                                    if (sponsorBlockEnabled) sponsorSegments.forEach { segment ->
                                        val (start, end) = CinemaGesturePolicy.timelineRange(segment.startSeconds, segment.endSeconds, total) ?: return@forEach
                                        val color = when (segment.category.lowercase()) {
                                            "sponsor" -> Color(0xFFFFB74D)
                                            "selfpromo" -> Color(0xFF64B5F6)
                                            "interaction" -> Color(0xFFBA68C8)
                                            "intro" -> Color(0xFF4DB6AC)
                                            "outro" -> Color(0xFFE57373)
                                            "preview" -> Color(0xFF90A4AE)
                                            "music_offtopic" -> Color(0xFFAED581)
                                            else -> Color(0xFFB0BEC5)
                                        }
                                        drawRect(
                                            color = color,
                                            topLeft = androidx.compose.ui.geometry.Offset(start * size.width, (size.height - trackHeight) / 2f),
                                            size = androidx.compose.ui.geometry.Size(((end - start) * size.width).coerceAtLeast(2.dp.toPx()), trackHeight)
                                        )
                                    }
                                    validChapters.forEach { chapter ->
                                        val position = CinemaGesturePolicy.chapterPosition(chapter.startTimeSeconds, total) ?: return@forEach
                                        drawRect(
                                            color = Color(0xFFE4CCFF),
                                            topLeft = androidx.compose.ui.geometry.Offset(position * size.width - 1.dp.toPx(), (size.height - 8.dp.toPx()) / 2f),
                                            size = androidx.compose.ui.geometry.Size(2.dp.toPx(), 8.dp.toPx())
                                        )
                                    }
                                }
                            }
                        }
                        Text(formatPlayerTime(total), color = Color.White.copy(alpha = 0.72f),
                            style = MaterialTheme.typography.labelSmall)
                    }
                    Row(
                        Modifier.fillMaxWidth().height(36.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        TextButton(
                            enabled = activeController != null && canPrevious,
                            onClick = {
                                if ((activeController?.currentPosition ?: 0L) > 3_000L) activeController?.seekTo(0L)
                                else onPrevious()
                            },
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                        ) { Text("Previous", color = Color.White, style = MaterialTheme.typography.labelSmall) }
                        TextButton(
                            enabled = activeController != null,
                            onClick = { activeController?.seekTo((activeController.currentPosition - 10_000L).coerceAtLeast(0L)) },
                            contentPadding = PaddingValues(horizontal = 7.dp, vertical = 0.dp)
                        ) { Text("−10", color = Color.White, style = MaterialTheme.typography.labelMedium) }
                        IconButton(
                            enabled = activeController != null,
                            onClick = {
                                if (activeController?.isPlaying == true) activeController.pause()
                                else activeController?.play()
                            },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (isPlaying) "Pause" else "Play",
                                tint = Color(0xFFE4CCFF),
                                modifier = Modifier.size(27.dp)
                            )
                        }
                        TextButton(
                            enabled = activeController != null,
                            onClick = { activeController?.seekTo((activeController.currentPosition + 10_000L).coerceAtMost(activeController.duration.takeIf { it > 0L } ?: Long.MAX_VALUE)) },
                            contentPadding = PaddingValues(horizontal = 7.dp, vertical = 0.dp)
                        ) { Text("+10", color = Color.White, style = MaterialTheme.typography.labelMedium) }
                        TextButton(
                            enabled = activeController != null && canNext,
                            onClick = onNext,
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                        ) { Text("Next", color = Color.White, style = MaterialTheme.typography.labelSmall) }
                        TextButton(
                            onClick = onPopOut,
                            contentPadding = PaddingValues(horizontal = 7.dp, vertical = 0.dp)
                        ) { Text("PiP", color = Color(0xFFC5A7FF), style = MaterialTheme.typography.labelSmall) }
                        IconButton(
                            onClick = { settingsSheetExpanded = true },
                            enabled = activeController != null,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(Icons.Default.Explore, contentDescription = "Player settings",
                                tint = Color(0xFFC5A7FF), modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        }

        if (settingsSheetExpanded && !inPipMode) {
            ModalBottomSheet(
                onDismissRequest = { settingsSheetExpanded = false },
                containerColor = Color(0xFF11131C),
                contentColor = Color.White,
                dragHandle = { BottomSheetDefaults.DragHandle(color = Color(0xFF8D83A8)) }
            ) {
                Column(
                    Modifier.fillMaxWidth().heightIn(max = 560.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("PLAYER CONTROL", style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFC5A7FF), letterSpacing = 1.2.sp)
                            Text("Tune your playback", style = MaterialTheme.typography.titleLarge,
                                color = Color.White)
                        }
                        Surface(shape = androidx.compose.foundation.shape.CircleShape, color = Color(0xFF252334)) {
                            Text("PEAK", Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                                color = Color(0xFFE5D8FF), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth().background(Color(0xFF1B1D29),
                            androidx.compose.foundation.shape.RoundedCornerShape(18.dp)).padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf("Playback", "Captions", "Enhance").forEach { tab ->
                            val selected = settingsTab == tab
                            Surface(
                                modifier = Modifier.weight(1f).clickable { settingsTab = tab },
                                shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                                color = if (selected) Color(0xFF5B438A) else Color.Transparent
                            ) {
                                Text(tab, Modifier.padding(vertical = 10.dp),
                                    color = if (selected) Color.White else Color(0xFFB8B4C5),
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                    style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                    when (settingsTab) {
                        "Playback" -> Surface(color = Color(0xFF1A1D28),
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp)) {
                            Column(Modifier.fillMaxWidth().padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text("Video quality", style = MaterialTheme.typography.titleSmall, color = Color.White)
                                        Text(streamVariants.getOrNull(selectedStreamIndex)?.let(::streamLabel) ?: "Auto",
                                            style = MaterialTheme.typography.labelSmall, color = Color(0xFFAAA5BA))
                                    }
                                    Text("QUALITY", style = MaterialTheme.typography.labelSmall, color = Color(0xFFC5A7FF))
                                }
                                Text(
                                    "Select a rendition. Resolution, frame rate and audio delivery are shown separately.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFFAAA5BA)
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    StreamVariantSelector.qualityOptionIndices(streamVariants).forEach { index ->
        val variant = streamVariants[index]
        val selected = index == selectedStreamIndex
        Surface(
            modifier = Modifier.fillMaxWidth().clickable {
                onSelectStream(
                    index,
                    controller?.currentPosition?.coerceAtLeast(0L) ?: positionMs,
                    controller?.playWhenReady ?: isPlaying
                )
                settingsSheetExpanded = false
            },
            shape = androidx.compose.foundation.shape.RoundedCornerShape(13.dp),
            color = if (selected) Color(0xFF38294F) else Color(0xFF20212B)
        ) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 54.dp).padding(horizontal = 13.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(streamPrimaryLabel(variant), color = Color.White, style = MaterialTheme.typography.titleSmall)
                    Text(streamDetailLabel(variant), color = Color(0xFFB8B2C6),
                        style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (selected) Text("✓", color = Color(0xFFE2C8FF), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}
                                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text("Auto PiP on Morph", style = MaterialTheme.typography.titleSmall, color = Color.White)
                                        Text("Keep video floating when switching to Swarlyx.", style = MaterialTheme.typography.labelSmall, color = Color(0xFFAAA5BA))
                                    }
                                    Switch(checked = autoPipOnMorph, onCheckedChange = onAutoPipOnMorphChange)
                                }
                                Text("Playback speed", style = MaterialTheme.typography.titleSmall, color = Color.White)
                                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                    listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f).forEach { speed ->
                                        FilterChip(selected = playbackSpeed == speed,
                                            onClick = {
                                                activeController?.setPlaybackSpeed(speed)
                                                playbackSpeed = speed
                                                captionScope.launch { PlaybackPreferences.setPlaybackSpeed(context, speed) }
                                            },
                                            label = { Text(if (speed == 1f) "1×" else "${speed}×") })
                                    }
                                }
                                 if (validChapters.isNotEmpty()) {
                                     HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                                     Text("Chapters", style = MaterialTheme.typography.titleSmall, color = Color.White)
                                     validChapters.forEach { chapter ->
                                         val isActiveChapter = chapter.startTimeSeconds == activeChapterStartSeconds
                                         TextButton(
                                             onClick = {
                                                 CinemaGesturePolicy.chapterSeekTargetMs(chapter.startTimeSeconds, total)
                                                     ?.let { target -> activeController?.seekTo(target) }
                                                 settingsSheetExpanded = false
                                             },
                                             contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                                         ) {
                                             Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                                 Text(formatPlayerTime(chapter.startTimeSeconds * 1000L),
                                                     color = if (isActiveChapter) Color(0xFFE4CCFF) else Color(0xFFC5A7FF),
                                                     style = MaterialTheme.typography.labelSmall)
                                                 Spacer(Modifier.width(10.dp))
                                                 Text(chapter.title, color = if (isActiveChapter) Color(0xFFE4CCFF) else Color.White,
                                                     maxLines = 1, overflow = TextOverflow.Ellipsis,
                                                     modifier = Modifier.weight(1f))
                                                 if (isActiveChapter) {
                                                     Text("NOW", color = Color(0xFFE4CCFF),
                                                         style = MaterialTheme.typography.labelSmall)
                                                 }
                                             }
                                         }
                                     }
                                 }

                            }
                        }
                        "Captions" -> Surface(color = Color(0xFF1A1D28),
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp)) {
                            Column(Modifier.fillMaxWidth().padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text("Subtitle language", style = MaterialTheme.typography.titleSmall, color = Color.White)
                                        Text(selectedCaptionLanguage?.let { code -> captions.firstOrNull { it.languageTag == code }?.label ?: code } ?: "Captions off",
                                            style = MaterialTheme.typography.labelSmall, color = Color(0xFFAAA5BA))
                                    }
                                    Text("CC", style = MaterialTheme.typography.labelSmall, color = Color(0xFFC5A7FF))
                                }
                                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                    FilterChip(selected = selectedCaptionLanguage == null,
                                        onClick = {
                                            selectedCaptionLanguage = null
                                            captionScope.launch { PlaybackPreferences.setCaptionLanguage(context, null) }
                                        }, label = { Text("Off") })
                                    captionOptions.forEach { track ->
                                        FilterChip(selected = selectedCaptionLanguage == track.languageTag,
                                            onClick = {
                                                selectedCaptionLanguage = track.languageTag
                                                captionScope.launch { PlaybackPreferences.setCaptionLanguage(context, track.languageTag) }
                                            },
                                            label = { Text(CaptionTrackSelector.displayLabel(track), maxLines = 1) })
                                    }
                                }
                                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text("High-contrast style", color = Color.White, style = MaterialTheme.typography.titleSmall)
                                        Text("Clear text over bright scenes", color = Color(0xFFAAA5BA),
                                            style = MaterialTheme.typography.labelSmall)
                                    }
                                    Switch(checked = subtitleHighContrast, onCheckedChange = { enabled ->
                                        subtitleHighContrast = enabled
                                        captionScope.launch { PlaybackPreferences.setSubtitleHighContrast(context, enabled) }
                                    })
                                }
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Text("Text size", Modifier.weight(1f), color = Color.White)
                                    TextButton(onClick = {
                                        subtitleTextScale = (subtitleTextScale - 0.006f).coerceAtLeast(0.035f)
                                        captionScope.launch { PlaybackPreferences.setSubtitleTextScale(context, subtitleTextScale) }
                                    }) { Text("A−") }
                                    Text("${(subtitleTextScale / 0.0533f * 100).roundToInt()}%",
                                        color = Color(0xFFC5A7FF), style = MaterialTheme.typography.labelMedium)
                                    TextButton(onClick = {
                                        subtitleTextScale = (subtitleTextScale + 0.006f).coerceAtMost(0.085f)
                                        captionScope.launch { PlaybackPreferences.setSubtitleTextScale(context, subtitleTextScale) }
                                    }) { Text("A+") }
                                }
                                TextButton(onClick = {
                                    subtitleTextScale = 0.0533f
                                    subtitleHighContrast = true
                                    captionScope.launch {
                                        PlaybackPreferences.setSubtitleTextScale(context, 0.0533f)
                                        PlaybackPreferences.setSubtitleHighContrast(context, true)
                                    }
                                }) { Text("Reset caption style", color = Color(0xFFC5A7FF)) }
                            }
                        }
                        else -> Surface(color = Color(0xFF1A1D28),
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp)) {
                            Column(Modifier.fillMaxWidth().padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                CommunityContributionPanel(
                                    videoId = mediaId,
                                    userId = sponsorBlockLocalUserId(context),
                                    currentPositionMs = positionMs,
                                    durationSeconds = (durationMs / 1000L).takeIf { it > 0L }?.toDouble(),
                                    branding = branding,
                                    sponsorSegments = sponsorSegments,
                                    api = communityApi,
                                    onBrandingRefresh = onBrandingRefresh,
                                    onSponsorSegmentsRefresh = onSponsorSegmentsRefresh
                                )
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text("SponsorBlock", style = MaterialTheme.typography.titleSmall, color = Color.White)
                                        Text("Automatically skip community-marked segments",
                                            style = MaterialTheme.typography.labelSmall, color = Color(0xFFAAA5BA))
                                    }
                                    Switch(checked = sponsorBlockEnabled, onCheckedChange = onSponsorBlockEnabledChange)
                                }
                                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Text("Skip categories", Modifier.weight(1f), color = Color.White)
                                    TextButton(onClick = { sponsorCategoriesExpanded = !sponsorCategoriesExpanded }) {
                                        Text(if (sponsorCategoriesExpanded) "Collapse" else "Customize",
                                            color = Color(0xFFC5A7FF))
                                    }
                                }
                                if (sponsorCategoriesExpanded) {
                                    SponsorCategories.all.chunked(2).forEach { categoryRow ->
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            categoryRow.forEach { category ->
                                                FilterChip(
                                                    modifier = Modifier.weight(1f),
                                                    selected = category in sponsorCategories,
                                                    onClick = {
                                                        val updated = if (category in sponsorCategories) sponsorCategories - category
                                                            else sponsorCategories + category
                                                        onSponsorCategoriesChange(updated)
                                                    },
                                                    label = { Text(category.replace('_', ' ').replaceFirstChar { it.uppercase() }, maxLines = 1) }
                                                )
                                            }
                                            if (categoryRow.size == 1) Spacer(Modifier.weight(1f))
                                        }
                                    }
                                }
                                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                                Text("Community segment feedback", color = Color.White,
                                    style = MaterialTheme.typography.titleSmall)
                                if (sponsorSegments.isEmpty()) {
                                    Text("No voteable segments are currently loaded for this video.",
                                        color = Color(0xFFAAA5BA), style = MaterialTheme.typography.labelSmall)
                                } else {
                                    sponsorSegments.take(8).forEach { segment ->
                                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                Text("${segment.startSeconds}s – ${segment.endSeconds}s",
                                                    color = Color.White, style = MaterialTheme.typography.labelMedium)
                                                Text(segment.category.replace('_', ' '),
                                                    color = Color(0xFFAAA5BA), style = MaterialTheme.typography.labelSmall)
                                            }
                                            TextButton(enabled = segment.uuid.isNotBlank(),
                                                onClick = { onVoteSponsorSegment(segment, true) }) { Text("Upvote") }
                                            TextButton(enabled = segment.uuid.isNotBlank(),
                                                onClick = { onVoteSponsorSegment(segment, false) }) { Text("Downvote") }
                                        }
                                    }
                                    if (sponsorSegments.size > 8) {
                                        Text("Showing 8 of ${sponsorSegments.size} segments.",
                                            color = Color(0xFFAAA5BA), style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                                sponsorVoteStatus?.let {
                                    Text(it, color = Color(0xFFC5A7FF), style = MaterialTheme.typography.labelSmall)
                                }
                                Text("Only enabled features and real provider data are shown.",
                                    color = Color(0xFFAAA5BA), style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }
            }
        }
        if (activeController == null && connectionError == null) {
            CircularProgressIndicator(Modifier.align(Alignment.Center))
        }
    }
}
