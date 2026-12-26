package app.vidxtube

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween

import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import java.net.HttpURLConnection
import java.net.URL
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.runtime.produceState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import android.os.Handler
import android.os.Looper
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material3.AlertDialog
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import app.vidxtube.core.player.VidXtubePlaybackService
import app.vidxtube.core.player.PlaybackCommands
import app.vidxtube.core.player.StreamErrorClassifier
import com.google.common.util.concurrent.ListenableFuture
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.vidxtube.core.database.AudioHistoryEntity
import app.vidxtube.core.database.AudioQueueEntity
import app.vidxtube.core.database.AudioPlaylistEntity
import app.vidxtube.core.database.AudioPlaylistTrackEntity
import app.vidxtube.core.database.LyricsCacheEntity
import app.vidxtube.core.database.LyricsSearchResult
import app.vidxtube.core.database.AudioLibraryEntity
import app.vidxtube.core.database.VidXtubeDatabase
import app.vidxtube.core.extractor.MusicSourceGateway
import app.vidxtube.core.extractor.YouTubeMusicRepository
import app.vidxtube.core.network.LyricsDocument
import app.vidxtube.core.network.LyricsRepository
import app.vidxtube.core.network.LyricsTimeline
import app.vidxtube.core.model.AudioTrack
import app.vidxtube.core.model.AudioEnginePreset
import app.vidxtube.core.model.AudioEqualizerBands
import app.vidxtube.core.model.AudioRepeatMode
import app.vidxtube.core.model.AudioQueuePolicy
import app.vidxtube.core.model.AudioRadioPolicy
import app.vidxtube.core.model.AudioArtist
import app.vidxtube.core.model.AudioPlaylist
import app.vidxtube.core.model.SearchContinuation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SwarlyxExperienceShell(
    onTransform: () -> Unit,
    content: @Composable (Modifier) -> Unit
) {
    Scaffold(
        containerColor = Color(0xFF090711),
        topBar = {
            TopAppBar(
                title = {
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text("SWARLYX", color = Color(0xFFE9C77A), fontWeight = FontWeight.Bold)
                        Text(
                            "Your Sound. Your World. Unbound.",
                            color = Color(0xFFAAA2B9),
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                },
                actions = {
                    TextButton(onClick = onTransform) {
                        Text("VIDXSROT", color = Color(0xFFE9C77A), fontWeight = FontWeight.Bold)
                    }
                },
                colors = androidx.compose.material3.TopAppBarDefaults.topAppBarColors(
                    containerColor = Color(0xFF090711),
                    titleContentColor = Color(0xFFF8F2FF)
                )
            )
        }
    ) { innerPadding ->
        content(Modifier.fillMaxSize().padding(innerPadding))
    }
}


private val SwarlyxRouteStackSaver: Saver<List<SwarlyxRoute>, List<String>> =
    Saver<List<SwarlyxRoute>, List<String>>(
        save = { stack -> stack.map(SwarlyxRoute::name) },
        restore = { saved ->
            saved.mapNotNull { name -> runCatching { SwarlyxRoute.valueOf(name) }.getOrNull() }
                .ifEmpty { listOf(SwarlyxRoute.DISCOVER) }
        }
    )

private val SwarlyxArtistSaver: Saver<AudioArtist?, List<String>> =
    Saver<AudioArtist?, List<String>>(
        save = { artist ->
            artist?.let { listOf(it.id, it.name, it.artworkUrl.orEmpty(), it.channelUrl) } ?: emptyList()
        },
        restore = { saved ->
            saved.takeIf { it.size == 4 }?.let {
                AudioArtist(it[0], it[1], it[2].takeIf(String::isNotBlank), it[3])
            }
        }
    )

private val SwarlyxCollectionSaver: Saver<AudioPlaylist?, List<String>> =
    Saver<AudioPlaylist?, List<String>>(
        save = { collection ->
            collection?.let {
                listOf(it.id, it.title, it.creatorName.orEmpty(), it.artworkUrl.orEmpty(),
                    it.trackCount?.toString().orEmpty(), it.sourceUrl)
            } ?: emptyList()
        },
        restore = { saved ->
            saved.takeIf { it.size == 6 }?.let {
                AudioPlaylist(it[0], it[1], it[2].takeIf(String::isNotBlank), it[3].takeIf(String::isNotBlank),
                    it[4].toIntOrNull(), it[5])
            }
        }
    )

@androidx.annotation.OptIn(markerClass = [UnstableApi::class])
@Composable
internal fun SwarlyxScreen(
    database: VidXtubeDatabase,
    repeatMode: AudioRepeatMode,
    shuffleEnabled: Boolean,
    shuffleOrder: List<Int>,
    onRepeatModeChange: (AudioRepeatMode) -> Unit,
    onShuffleChange: (Boolean) -> Unit,
    onQueueChanged: (List<AudioTrack>) -> Unit,
    onPlay: (List<AudioTrack>, Int) -> Unit,
    currentTrackId: String?,
    onPlaybackSnapshot: (positionMs: Long, playWhenReady: Boolean, isPlaying: Boolean) -> Unit,
    onTrackTransition: (mediaId: String) -> Unit,
    onRecoverableStreamError: (positionMs: Long) -> Boolean,
    modifier: Modifier = Modifier
) {
    val repository = remember { MusicSourceGateway(YouTubeMusicRepository()) }
    val scope = rememberCoroutineScope()
    // Serialize queue read-modify-write operations so rapid user actions cannot
    // commit stale snapshots over newer enqueue, play-selection, or removal work.
    val audioQueueMutex = remember { Mutex() }
    val context = androidx.compose.ui.platform.LocalContext.current
    val uriHandler = LocalUriHandler.current
    var controller by remember { mutableStateOf<MediaController?>(null) }
    var audioEnginePreset by rememberSaveable {
        mutableStateOf(
            AudioEnginePreset.fromId(
                context.getSharedPreferences("dhwyani_audio_engine", android.content.Context.MODE_PRIVATE)
                    .getString("preset", AudioEnginePreset.FLAT.name)
            )
        )
    }
    var customEqGains by remember {
        mutableStateOf(
            context.getSharedPreferences("dhwyani_audio_engine", android.content.Context.MODE_PRIVATE)
                .getString(PlaybackCommands.EXTRA_CUSTOM_EQ, null)
                ?.let(AudioEqualizerBands::parseEncoded)
                ?: List(10) { 0 }
        )
    }
    var customEqActive by remember {
        mutableStateOf(
            context.getSharedPreferences("dhwyani_audio_engine", android.content.Context.MODE_PRIVATE)
                .getString(PlaybackCommands.EXTRA_CUSTOM_EQ, null)
                ?.let(AudioEqualizerBands::parseEncoded) != null
        )
    }
    var customEqExpanded by rememberSaveable { mutableStateOf(false) }
    var preampMillibels by rememberSaveable {
        mutableStateOf(
            context.getSharedPreferences("dhwyani_audio_engine", android.content.Context.MODE_PRIVATE)
                .getInt(PlaybackCommands.EXTRA_AUDIO_PREAMP, 0).coerceIn(-1_200, 0)
        )
    }
    var dspCapabilityLabel by remember { mutableStateOf("DSP status appears during Swarlyx playback") }
    LaunchedEffect(controller) {
        while (controller != null) {
            val prefs = context.getSharedPreferences("dhwyani_audio_engine", android.content.Context.MODE_PRIVATE)
            if (!prefs.getBoolean("cap_session_active", false)) {
                dspCapabilityLabel = "DSP status appears during Swarlyx playback"
            } else {
                val eq = prefs.getBoolean("cap_eq_available", false)
                val eqActive = prefs.getBoolean("cap_eq_active", false)
                val bass = prefs.getBoolean("cap_bass_available", false)
                val bassActive = prefs.getBoolean("cap_bass_active", false)
                val spatial = prefs.getBoolean("cap_virtualizer_available", false)
                val spatialActive = prefs.getBoolean("cap_virtualizer_active", false)
                val limiter = prefs.getBoolean("cap_limiter_available", false)
                val limiterActive = prefs.getBoolean("cap_limiter_active", false)
                val capabilities = buildList {
                    add(if (eq) if (eqActive) "EQ active" else "EQ available" else "EQ unsupported")
                    add(if (bass) if (bassActive) "Bass active" else "Bass available · off" else "Bass unsupported")
                    add(if (spatial) if (spatialActive) "Spatial active" else "Spatial available · off" else "Spatial unsupported")
                    add(if (limiter) if (limiterActive) "Peak limiter active" else "Peak limiter available · off" else "Peak limiter unsupported")
                }
                dspCapabilityLabel = capabilities.joinToString("  ·  ")
            }
            delay(1_000L)
        }
    }
    var isPlaying by remember { mutableStateOf(false) }
    var positionMs by remember { mutableStateOf(0L) }
    var durationMs by remember { mutableStateOf(0L) }
    var nowPlayingOpen by rememberSaveable { mutableStateOf(false) }
    var lyricsFullScreenOpen by rememberSaveable { mutableStateOf(false) }
    var lyricsRomanizationEnabled by rememberSaveable { mutableStateOf(false) }
    val lyricsRepository = remember { LyricsRepository() }
    val lyricsListState = rememberLazyListState()
    var lyricsLoading by remember { mutableStateOf(false) }
    var lyricsLoadJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var lyricsDocument by remember { mutableStateOf<LyricsDocument?>(null) }
    var lyricOffsetMs by remember { mutableStateOf(0L) }
    var lyricsError by remember { mutableStateOf<String?>(null) }
    var playbackError by remember { mutableStateOf<String?>(null) }
    var radioLoading by remember { mutableStateOf(false) }
    var radioMessage by remember { mutableStateOf<String?>(null) }

    DisposableEffect(context) {
        val token = SessionToken(
            context.applicationContext,
            ComponentName(context.applicationContext, VidXtubePlaybackService::class.java)
        )
        val future: ListenableFuture<MediaController> =
            MediaController.Builder(context.applicationContext, token).buildAsync()
        future.addListener({
            runCatching { controller = future.get() }
        }, java.util.concurrent.Executor { command ->
            Handler(Looper.getMainLooper()).post(command)
        })
        onDispose { MediaController.releaseFuture(future) }
    }

    val activeController = controller
    DisposableEffect(activeController, onTrackTransition) {
        val listener = activeController?.let { player ->
            object : Player.Listener {
                override fun onIsPlayingChanged(playing: Boolean) {
                    isPlaying = playing
                }
                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (playbackState == Player.STATE_READY) playbackError = null
                }
                override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                    val recovered = StreamErrorClassifier.isRecoverable(error) &&
                        onRecoverableStreamError(player.currentPosition.coerceAtLeast(0L))
                    if (!recovered) {
                        playbackError = error.message?.takeIf(String::isNotBlank)
                            ?: "Swarlyx couldn't play this audio stream. Try another track."
                    }
                }
                override fun onMediaMetadataChanged(mediaMetadata: androidx.media3.common.MediaMetadata) {
                    isPlaying = player.isPlaying
                }
                override fun onMediaItemTransition(
                    mediaItem: androidx.media3.common.MediaItem?,
                    reason: Int
                ) {
                    val item = mediaItem ?: return
                    val videoId = item.mediaId.takeIf { it.matches(Regex("[A-Za-z0-9_-]{11}")) } ?: return
                    onTrackTransition(videoId)
                    val metadata = item.mediaMetadata
                    val title = metadata.title?.toString()?.takeIf(String::isNotBlank) ?: return
                    val artist = metadata.artist?.toString()?.takeIf(String::isNotBlank)
                    val artwork = metadata.artworkUri?.toString()
                    val duration = player.duration.takeIf { it > 0L }
                    scope.launch {
                        database.dao().recordAudioHistory(
                            AudioHistoryEntity(
                                videoId = videoId,
                                title = title,
                                artistName = artist,
                                artworkUrl = artwork,
                                durationMs = duration,
                                watchUrl = "https://www.youtube.com/watch?v=$videoId",
                                playedAt = System.currentTimeMillis()
                            )
                        )
                    }
                }
            }.also {
                isPlaying = player.isPlaying
                player.addListener(it)
            }
        }
        onDispose { if (listener != null) activeController?.removeListener(listener) }
    }
    LaunchedEffect(controller) {
        val player = controller ?: return@LaunchedEffect
        var lastSnapshotTick = System.currentTimeMillis()
        var lastListeningPersistTick = lastSnapshotTick
        while (true) {
            val now = System.currentTimeMillis()
            val elapsed = (now - lastListeningPersistTick).coerceIn(0L, 5_000L)
            val activeId = player.currentMediaItem?.mediaId
                ?.takeIf { it.matches(Regex("[A-Za-z0-9_-]{11}")) }
            if (elapsed >= 1_000L) {
                if (player.isPlaying && activeId != null) {
                    database.dao().addAudioListeningTime(activeId, elapsed)
                }
                lastListeningPersistTick = now
            }
            lastSnapshotTick = now
            positionMs = player.currentPosition.coerceAtLeast(0L)
            durationMs = player.duration.takeIf { it > 0L } ?: 0L
            onPlaybackSnapshot(positionMs, player.playWhenReady, player.isPlaying)
            delay(100L)
        }
    }

    val currentMediaId = activeController?.currentMediaItem?.mediaId
    LaunchedEffect(currentMediaId) {
        // Cancel provider work for the previous track as soon as the MediaSession
        // identity changes; the request-side ID checks remain a second safety net.
        lyricsLoadJob?.cancel()
        lyricsLoadJob = null
        lyricsDocument = null
        lyricOffsetMs = 0L
        lyricsError = null
        lyricsLoading = false
    }

    var query by rememberSaveable { mutableStateOf("") }
    var lyricsSearchQuery by rememberSaveable { mutableStateOf("") }
    var lyricsSearchResults by remember { mutableStateOf(emptyList<LyricsSearchResult>()) }
    var lyricsSearchError by remember { mutableStateOf<String?>(null) }
    var lyricsSearchLoading by remember { mutableStateOf(false) }
    var tracks by remember { mutableStateOf(emptyList<AudioTrack>()) }
    var artists by remember { mutableStateOf(emptyList<AudioArtist>()) }
    var collections by remember { mutableStateOf(emptyList<AudioPlaylist>()) }
    var searchCategory by rememberSaveable { mutableStateOf("songs") }
    var activeCollection by rememberSaveable(stateSaver = SwarlyxCollectionSaver) {
        mutableStateOf<AudioPlaylist?>(null)
    }
    var activeArtist by rememberSaveable(stateSaver = SwarlyxArtistSaver) {
        mutableStateOf<AudioArtist?>(null)
    }
    var artistTracks by remember { mutableStateOf(emptyList<AudioTrack>()) }
    var artistContinuation by remember { mutableStateOf<SearchContinuation?>(null) }
    var artistLoading by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var loadingMore by remember { mutableStateOf(false) }
    var searched by rememberSaveable { mutableStateOf(false) }
    var continuation by remember { mutableStateOf<SearchContinuation?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var routeStack by rememberSaveable(stateSaver = SwarlyxRouteStackSaver) {
        mutableStateOf(listOf(SwarlyxRoute.DISCOVER))
    }
    val activeRoute = routeStack.lastOrNull() ?: SwarlyxRoute.DISCOVER
    val activeSection = SwarlyxNavigationPolicy.section(routeStack)
    val libraryOpen = activeSection == SwarlyxRoute.LIBRARY
    val queueOpen = activeSection == SwarlyxRoute.QUEUE
    val historyOpen = activeSection == SwarlyxRoute.HISTORY
    val playlistsOpen = activeSection == SwarlyxRoute.PLAYLISTS
    var selectedPlaylistId by rememberSaveable { mutableStateOf<String?>(null) }

    fun pushRoute(route: SwarlyxRoute) {
        routeStack = SwarlyxNavigationPolicy.push(routeStack, route)
    }
    fun closeTopRoute(route: SwarlyxRoute) {
        if (routeStack.lastOrNull() == route) routeStack = SwarlyxNavigationPolicy.back(routeStack)
    }
    fun navigateTo(route: SwarlyxRoute) {
        routeStack = SwarlyxNavigationPolicy.navigate(route)
        selectedPlaylistId = null
        activeArtist = null
        activeCollection = null
        artistTracks = emptyList()
        artistContinuation = null
    }
    fun closeArtistDetail() {
        activeArtist = null
        artistTracks = emptyList()
        artistContinuation = null
        error = null
        closeTopRoute(SwarlyxRoute.ARTIST_DETAIL)
    }
    fun closeCollectionDetail() {
        activeCollection = null
        continuation = null
        closeTopRoute(SwarlyxRoute.COLLECTION_DETAIL)
    }
    fun openNowPlaying() {
        if (!nowPlayingOpen) {
            nowPlayingOpen = true
            pushRoute(SwarlyxRoute.NOW_PLAYING)
        }
    }
    fun closeNowPlaying() {
        nowPlayingOpen = false
        closeTopRoute(SwarlyxRoute.NOW_PLAYING)
    }
    fun openImmersiveLyrics() {
        if (!lyricsFullScreenOpen) {
            lyricsFullScreenOpen = true
            pushRoute(SwarlyxRoute.IMMERSIVE_LYRICS)
        }
    }
    fun closeImmersiveLyrics() {
        lyricsFullScreenOpen = false
        closeTopRoute(SwarlyxRoute.IMMERSIVE_LYRICS)
    }
    var trackToAdd by remember { mutableStateOf<AudioTrack?>(null) }
    var newPlaylistName by remember { mutableStateOf("") }
    var createPlaylistOpen by remember { mutableStateOf(false) }
    var renamePlaylistId by remember { mutableStateOf<String?>(null) }
    var renamePlaylistName by remember { mutableStateOf("") }
    var clearHistoryConfirm by remember { mutableStateOf(false) }
    var clearLibraryConfirm by remember { mutableStateOf(false) }
    var savedLibraryQuery by rememberSaveable { mutableStateOf("") }
    var savedLibrarySort by rememberSaveable { mutableStateOf("recent") }
    var libraryMode by rememberSaveable { mutableStateOf("saved") }
    val queuedEntities by database.dao().observeAudioQueue().collectAsState(initial = emptyList())
    val queuedTracks = remember(queuedEntities) { queuedEntities.map { AudioTrack(it.videoId, it.title, it.artistName, it.artistId, it.artworkUrl, it.durationMs, it.watchUrl) } }
    LaunchedEffect(activeController, repeatMode) {
        activeController?.repeatMode = if (
            AudioQueuePolicy.shouldRepeatCurrent(queuedTracks.size, repeatMode)
        ) {
            Player.REPEAT_MODE_ONE
        } else {
            // Repeat-all is managed by the queue's staged successor. Repeating
            // the whole Media3 playlist could replay a stale queue snapshot.
            Player.REPEAT_MODE_OFF
        }
    }
    // Rehydrate the app-level playback coordinator from Room whenever Swarlyx
    // enters composition or its persisted queue changes. Without this handoff,
    // process restoration can leave audio auto-advance with an empty in-memory queue.
    LaunchedEffect(queuedTracks) {
        onQueueChanged(queuedTracks)
    }
    val savedTracks by database.dao().observeAudioLibrary().collectAsState(initial = emptyList())
    val historyEntities by database.dao().observeAudioHistory().collectAsState(initial = emptyList())
    val audioPlaylists by database.dao().observeAudioPlaylists().collectAsState(initial = emptyList())
    val playlistTrackEntities by database.dao().observeAudioPlaylistTracks(selectedPlaylistId.orEmpty()).collectAsState(initial = emptyList())
    val selectedPlaylistTracks = remember(playlistTrackEntities) {
        playlistTrackEntities.map { AudioTrack(it.videoId, it.title, it.artistName, it.artistId, it.artworkUrl, it.durationMs, it.watchUrl) }
    }
    val historyTracks = remember(historyEntities) { historyEntities.map { AudioTrack(it.videoId, it.title, it.artistName, null, it.artworkUrl, it.durationMs, it.watchUrl) } }
    val savedIds = remember(savedTracks) { savedTracks.map { it.videoId }.toSet() }
    val visibleSavedTracks = remember(savedTracks, savedLibraryQuery, savedLibrarySort) {
        val query = savedLibraryQuery.trim()
        val filtered = savedTracks.filter { track ->
            query.isBlank() || track.title.contains(query, ignoreCase = true) ||
                track.artistName.orEmpty().contains(query, ignoreCase = true)
        }
        when (savedLibrarySort) {
            "title" -> filtered.sortedWith(compareBy<AudioLibraryEntity, String>(String.CASE_INSENSITIVE_ORDER) { it.title })
            "artist" -> filtered.sortedWith(compareBy<AudioLibraryEntity, String>(String.CASE_INSENSITIVE_ORDER) { it.artistName.orEmpty() }.thenBy { it.title })
            else -> filtered
        }
    }

    fun searchCachedLyrics() {
        val terms = lyricsSearchQuery.trim().split(Regex("\\s+")).filter(String::isNotBlank).take(8)
        if (terms.isEmpty()) {
            lyricsSearchResults = emptyList()
            lyricsSearchError = null
            return
        }
        val matchQuery = terms.joinToString(" AND ") { "\"" + it.replace("\"", "") + "\"" }
        scope.launch {
            lyricsSearchLoading = true
            lyricsSearchError = null
            try {
                lyricsSearchResults = database.dao().searchCachedLyrics(matchQuery)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                lyricsSearchResults = emptyList()
                lyricsSearchError = failure.localizedMessage?.takeIf(String::isNotBlank)
                    ?: "The cached lyrics search could not be completed."
            } finally {
                lyricsSearchLoading = false
            }
        }
    }

    fun addTrackToPlaylist(playlistId: String, track: AudioTrack) {
        scope.launch {
            try {
                database.dao().addAudioPlaylistTrackToEnd(
                    AudioPlaylistTrackEntity(
                        playlistId = playlistId, videoId = track.videoId, title = track.title,
                        artistName = track.artistName, artistId = track.artistId, artworkUrl = track.artworkUrl,
                        durationMs = track.durationMs, watchUrl = track.watchUrl, sortOrder = 0
                    )
                )
                trackToAdd = null
                error = null
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (exception: Exception) {
                error = exception.localizedMessage?.takeIf(String::isNotBlank)
                    ?: "The track could not be added to this playlist."
            }
        }
    }

    fun enqueueTrack(track: AudioTrack) {
        scope.launch {
            try {
                audioQueueMutex.withLock {
                    val current = database.dao().getAudioQueue().map {
                        AudioTrack(it.videoId, it.title, it.artistName, it.artistId, it.artworkUrl, it.durationMs, it.watchUrl)
                    }
                    if (current.any { it.videoId == track.videoId }) return@withLock
                    val updated = current + track
                    database.dao().replaceAudioQueue(updated.mapIndexed { order, item ->
                        AudioQueueEntity(
                            videoId = item.videoId, title = item.title, artistName = item.artistName,
                            artistId = item.artistId, artworkUrl = item.artworkUrl, durationMs = item.durationMs,
                            watchUrl = item.watchUrl, queueOrder = order
                        )
                    })
                    onQueueChanged(updated)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (exception: Exception) {
                error = exception.localizedMessage?.takeIf(String::isNotBlank)
                    ?: "The track could not be added to the audio queue."
            }
        }
    }

    fun moveQueuedTrack(fromIndex: Int, toIndex: Int) {
        scope.launch {
            try {
                audioQueueMutex.withLock {
                    val latest = database.dao().getAudioQueue().map {
                        AudioTrack(it.videoId, it.title, it.artistName, it.artistId, it.artworkUrl, it.durationMs, it.watchUrl)
                    }
                    if (fromIndex !in latest.indices || toIndex !in latest.indices) return@withLock
                    val reordered = AudioQueuePolicy.move(latest, fromIndex, toIndex)
                    if (reordered == latest) return@withLock
                    database.dao().replaceAudioQueue(reordered.mapIndexed { order, track ->
                        AudioQueueEntity(
                            videoId = track.videoId, title = track.title, artistName = track.artistName,
                            artistId = track.artistId, artworkUrl = track.artworkUrl, durationMs = track.durationMs,
                            watchUrl = track.watchUrl, queueOrder = order
                        )
                    })
                    onQueueChanged(reordered)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (exception: Exception) {
                error = exception.localizedMessage?.takeIf(String::isNotBlank)
                    ?: "The queue order could not be updated."
            }
        }
    }

    fun playTracks(source: List<AudioTrack>, selectedIndex: Int) {
        val queue = source.distinctBy(AudioTrack::videoId)
        val index = queue.indexOfFirst { it.videoId == source.getOrNull(selectedIndex)?.videoId }
        if (queue.isEmpty() || index < 0) return
        scope.launch {
            error = null
            try {
                audioQueueMutex.withLock {
                    // Commit the new ordered queue before starting playback. Otherwise a
                    // fast process death can restore the previous queue while the new
                    // track is already playing. Keep playback start inside the lock so
                    // another queue mutation cannot overtake this selected queue.
                    database.dao().replaceAudioQueue(queue.mapIndexed { order, track ->
                        AudioQueueEntity(
                            videoId = track.videoId, title = track.title, artistName = track.artistName,
                            artistId = track.artistId, artworkUrl = track.artworkUrl, durationMs = track.durationMs,
                            watchUrl = track.watchUrl, queueOrder = order
                        )
                    })
                    onQueueChanged(queue)
                    onPlay(queue, index)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (exception: Exception) {
                error = exception.localizedMessage?.takeIf(String::isNotBlank)
                    ?: "The audio queue could not be saved. Playback was not started."
            }
        }
    }

    fun startRadio(seed: AudioTrack) {
        if (radioLoading) return
        scope.launch {
            radioLoading = true
            radioMessage = "Finding songs with a similar sound…"
            try {
                val candidates = mutableListOf<AudioTrack>()
                var page = repository.loadRadioTracks(seed)
                candidates += page.tracks
                var continuation = page.continuation
                var pages = 1
                while (candidates.size < 40 && continuation != null && pages < 4) {
                    page = repository.loadRadioTracks(seed, continuation)
                    candidates += page.tracks
                    continuation = page.continuation
                    pages++
                }
                val existing = database.dao().getAudioQueue().map {
                    AudioTrack(it.videoId, it.title, it.artistName, it.artistId, it.artworkUrl, it.durationMs, it.watchUrl)
                }
                val recommendations = AudioRadioPolicy.select(seed, existing, candidates, limit = 30)
                if (recommendations.isEmpty()) {
                    radioMessage = "YouTube Music didn't return enough distinct related songs. Your queue is unchanged."
                } else {
                    audioQueueMutex.withLock {
                        val current = database.dao().getAudioQueue().map {
                            AudioTrack(it.videoId, it.title, it.artistName, it.artistId, it.artworkUrl, it.durationMs, it.watchUrl)
                        }
                        val additions = AudioRadioPolicy.select(seed, current, candidates, limit = 30)
                        if (additions.isNotEmpty()) {
                            val updated = current + additions
                            database.dao().replaceAudioQueue(updated.mapIndexed { order, track ->
                                AudioQueueEntity(
                                    videoId = track.videoId, title = track.title, artistName = track.artistName,
                                    artistId = track.artistId, artworkUrl = track.artworkUrl,
                                    durationMs = track.durationMs, watchUrl = track.watchUrl, queueOrder = order
                                )
                            })
                            onQueueChanged(updated)
                            radioMessage = "Radio added ${additions.size} distinct songs to Up Next."
                        } else {
                            radioMessage = "Your current queue already contains these recommendations."
                        }
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (exception: Exception) {
                radioMessage = exception.localizedMessage?.takeIf(String::isNotBlank)
                    ?: "Couldn't build a radio queue right now. Your current queue is unchanged."
            } finally {
                radioLoading = false
            }
        }
    }

    fun search() {
        val term = query.trim()
        if (term.isEmpty() || loading) return
        scope.launch {
            loading = true
            searched = true
            error = null
            tracks = emptyList()
            artists = emptyList()
            collections = emptyList()
            activeCollection = null
            continuation = null
            try {
                when (searchCategory) {
                    "artists" -> {
                        val page = repository.searchArtists(term)
                        artists = page.artists
                        continuation = page.continuation
                        if (artists.isEmpty()) error = "No artist results were returned."
                    }
                    "albums" -> {
                        val page = repository.searchAlbums(term)
                        collections = page.playlists
                        continuation = page.continuation
                        if (collections.isEmpty()) error = "No album results were returned."
                    }
                    "playlists" -> {
                        val page = repository.searchPlaylists(term)
                        collections = page.playlists
                        continuation = page.continuation
                        if (collections.isEmpty()) error = "No playlist results were returned."
                    }
                    else -> {
                        val page = repository.searchSongs(term)
                        tracks = page.tracks
                        continuation = page.continuation
                        if (tracks.isEmpty()) error = "No song results were returned for this search."
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                error = failure.localizedMessage?.takeIf(String::isNotBlank)
                    ?: "YouTube Music search could not be completed."
            } finally {
                loading = false
            }
        }
    }

    fun openCollection(collection: AudioPlaylist) {
        activeCollection = collection
        pushRoute(SwarlyxRoute.COLLECTION_DETAIL)
        searchCategory = "songs"
        loading = true
        scope.launch {
            error = null
            tracks = emptyList()
            try {
                val page = repository.loadPlaylistTracks(collection.sourceUrl)
                tracks = page.tracks
                continuation = page.continuation
                searched = true
                if (tracks.isEmpty()) error = "This collection returned no playable tracks."
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                error = failure.localizedMessage?.takeIf(String::isNotBlank)
                    ?: "This YouTube Music collection could not be opened."
            } finally {
                loading = false
            }
        }
    }

    fun openArtist(artist: AudioArtist) {
        activeArtist = artist
        pushRoute(SwarlyxRoute.ARTIST_DETAIL)
        artistTracks = emptyList()
        artistContinuation = null
        artistLoading = true
        error = null
        scope.launch {
            try {
                val page = repository.loadArtistTracks(artist.channelUrl)
                artistTracks = page.tracks
                artistContinuation = page.continuation
                if (artistTracks.isEmpty()) error = "No public tracks were returned for this artist."
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                error = failure.localizedMessage?.takeIf(String::isNotBlank)
                    ?: "This artist's catalogue could not be loaded."
            } finally {
                artistLoading = false
            }
        }
    }

    LaunchedEffect(activeArtist?.channelUrl) {
        val artist = activeArtist ?: return@LaunchedEffect
        if (artistTracks.isNotEmpty() || artistLoading) return@LaunchedEffect
        artistLoading = true
        try {
            val page = repository.loadArtistTracks(artist.channelUrl)
            artistTracks = page.tracks
            artistContinuation = page.continuation
            if (artistTracks.isEmpty()) error = "No public tracks were returned for this artist."
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            error = failure.localizedMessage?.takeIf(String::isNotBlank)
                ?: "This artist's catalogue could not be loaded."
        } finally {
            artistLoading = false
        }
    }

    LaunchedEffect(activeCollection?.sourceUrl) {
        val collection = activeCollection ?: return@LaunchedEffect
        if (tracks.isNotEmpty() || loading) return@LaunchedEffect
        loading = true
        error = null
        try {
            val page = repository.loadPlaylistTracks(collection.sourceUrl)
            tracks = page.tracks
            continuation = page.continuation
            searched = true
            if (tracks.isEmpty()) error = "This collection returned no playable tracks."
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            error = failure.localizedMessage?.takeIf(String::isNotBlank)
                ?: "This YouTube Music collection could not be opened."
        } finally {
            loading = false
        }
    }

    fun loadMoreArtistTracks() {
        val artist = activeArtist ?: return
        val next = artistContinuation ?: return
        if (artistLoading || loadingMore) return
        scope.launch {
            loadingMore = true
            try {
                val page = repository.loadArtistTracks(artist.channelUrl, next)
                artistTracks = (artistTracks + page.tracks).distinctBy(AudioTrack::videoId)
                artistContinuation = page.continuation
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                error = failure.localizedMessage?.takeIf(String::isNotBlank)
                    ?: "More artist tracks could not be loaded."
            } finally {
                loadingMore = false
            }
        }
    }

    fun loadMore() {
        val next = continuation ?: return
        if (loading || loadingMore) return
        scope.launch {
            loadingMore = true
            error = null
            try {
                if (activeCollection != null) {
                    val page = repository.loadPlaylistTracks(activeCollection!!.sourceUrl, next)
                    tracks = (tracks + page.tracks).distinctBy(AudioTrack::videoId)
                    continuation = page.continuation
                } else when (searchCategory) {
                    "artists" -> {
                        val page = repository.searchArtists(query.trim(), next)
                        artists = (artists + page.artists).distinctBy(AudioArtist::id)
                        continuation = page.continuation
                    }
                    "albums" -> {
                        val page = repository.searchAlbums(query.trim(), next)
                        collections = (collections + page.playlists).distinctBy(AudioPlaylist::id)
                        continuation = page.continuation
                    }
                    "playlists" -> {
                        val page = repository.searchPlaylists(query.trim(), next)
                        collections = (collections + page.playlists).distinctBy(AudioPlaylist::id)
                        continuation = page.continuation
                    }
                    else -> {
                        val page = repository.searchSongs(query.trim(), next)
                        tracks = (tracks + page.tracks).distinctBy(AudioTrack::videoId)
                        continuation = page.continuation
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                error = failure.localizedMessage?.takeIf(String::isNotBlank)
                    ?: "More music results could not be loaded."
            } finally {
                loadingMore = false
            }
        }
    }

    // Swarlyx owns a typed, saveable stack for every in-shell destination.
    // Handle Back here before the Activity-level VidxSrot handler.
    val hasSwarlyxBackStack = routeStack.size > 1
    BackHandler(enabled = hasSwarlyxBackStack) {
        when (activeRoute) {
            SwarlyxRoute.IMMERSIVE_LYRICS -> lyricsFullScreenOpen = false
            SwarlyxRoute.NOW_PLAYING -> nowPlayingOpen = false
            SwarlyxRoute.PLAYLIST_DETAIL -> selectedPlaylistId = null
            SwarlyxRoute.ARTIST_DETAIL -> {
                activeArtist = null
                artistTracks = emptyList()
                artistContinuation = null
            }
            SwarlyxRoute.COLLECTION_DETAIL -> {
                activeCollection = null
                continuation = null
            }
            else -> Unit
        }
        routeStack = SwarlyxNavigationPolicy.back(routeStack)
    }

    Column(
        modifier = modifier.fillMaxSize().background(Color(0xFF090711)).padding(horizontal = 18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.padding(top = 18.dp)) {
            Text(
                "SWARLYX",
                color = Color(0xFFE9C77A),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                "Your Sound. Your World. Unbound.",
                color = Color(0xFFF8F2FF),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                "A dedicated YouTube music experience",
                color = Color(0xFFAAA2B9),
                style = MaterialTheme.typography.bodyMedium
            )
        }

        playbackError?.let {
            Text(it, color = Color(0xFFE7A6A6), style = MaterialTheme.typography.bodySmall)
        }

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            shape = RoundedCornerShape(18.dp),
            placeholder = { Text("Search songs, artists…") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            trailingIcon = {
                IconButton(onClick = ::search, enabled = query.isNotBlank() && !loading) {
                    Icon(Icons.Default.PlayArrow, contentDescription = "Search music")
                }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { search() })
        )

        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(selected = searchCategory == "songs", onClick = { searchCategory = "songs"; closeCollectionDetail() }, label = { Text("Songs") })
            FilterChip(selected = searchCategory == "artists", onClick = { searchCategory = "artists"; closeCollectionDetail() }, label = { Text("Artists") })
            FilterChip(selected = searchCategory == "albums", onClick = { searchCategory = "albums"; closeCollectionDetail() }, label = { Text("Albums") })
            FilterChip(selected = searchCategory == "playlists", onClick = { searchCategory = "playlists"; closeCollectionDetail() }, label = { Text("Playlists") })
        }

        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(selected = activeSection == SwarlyxRoute.DISCOVER, onClick = { navigateTo(SwarlyxRoute.DISCOVER) }, label = { Text("Discover") })
            FilterChip(selected = libraryOpen, onClick = { navigateTo(SwarlyxRoute.LIBRARY) }, label = { Text("Library") })
            FilterChip(selected = queueOpen, onClick = { navigateTo(SwarlyxRoute.QUEUE) }, label = { Text("Queue") })
            FilterChip(selected = historyOpen, onClick = { navigateTo(SwarlyxRoute.HISTORY) }, label = { Text("History") })
            FilterChip(selected = playlistsOpen, onClick = { navigateTo(SwarlyxRoute.PLAYLISTS) }, label = { Text("Playlists") })
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (playlistsOpen) "YOUR PLAYLISTS" else if (queueOpen) "UP NEXT" else if (historyOpen) "RECENTLY PLAYED" else if (libraryOpen) "SAVED SONGS" else "SONGS", color = Color(0xFFE9C77A), fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.weight(1f))
            Text("Powered by YouTube Music search", color = Color(0xFF827A91),
                style = MaterialTheme.typography.labelSmall)
        }

        when {
            playlistsOpen -> {
                if (selectedPlaylistId == null) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${audioPlaylists.size} playlists", color = Color(0xFFAAA2B9))
                            Spacer(Modifier.weight(1f))
                            TextButton(onClick = { newPlaylistName = ""; createPlaylistOpen = true }) {
                                Text("New playlist", color = Color(0xFFE9C77A))
                            }
                        }
                        if (audioPlaylists.isEmpty()) {
                            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                                Text("Create a playlist to organise your music.", color = Color(0xFFAAA2B9))
                            }
                        } else LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(audioPlaylists, key = AudioPlaylistEntity::playlistId) { playlist ->
                                Row(
                                    modifier = Modifier.fillMaxWidth()
                                        .background(Color(0xFF171320), RoundedCornerShape(16.dp))
                                        .clickable { selectedPlaylistId = playlist.playlistId; pushRoute(SwarlyxRoute.PLAYLIST_DETAIL) }
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.MusicNote, contentDescription = null, tint = Color(0xFFE9C77A))
                                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                                        Text(playlist.name, color = Color.White, maxLines = 1)
                                        Text("Open playlist", color = Color(0xFFAAA2B9), style = MaterialTheme.typography.bodySmall)
                                    }
                                    TextButton(onClick = {
                                        renamePlaylistId = playlist.playlistId
                                        renamePlaylistName = playlist.name
                                    }) {
                                        Text("Rename", color = Color(0xFFE9C77A))
                                    }
                                    TextButton(onClick = {
                                        scope.launch {
                                            try {
                                                database.dao().deleteAudioPlaylist(playlist.playlistId)
                                                if (selectedPlaylistId == playlist.playlistId) selectedPlaylistId = null
                                            } catch (cancelled: CancellationException) {
                                                throw cancelled
                                            } catch (failure: Exception) {
                                                error = failure.localizedMessage?.takeIf(String::isNotBlank)
                                                    ?: "The playlist could not be deleted."
                                            }
                                        }
                                    }) {
                                        Text("Delete", color = Color(0xFFB9AEC8))
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = { selectedPlaylistId = null; closeTopRoute(SwarlyxRoute.PLAYLIST_DETAIL) }) {
                                Text("← All playlists", color = Color(0xFFE9C77A))
                            }
                            Column(Modifier.weight(1f)) {
                                Text(
                                    audioPlaylists.firstOrNull { it.playlistId == selectedPlaylistId }?.name ?: "Playlist",
                                    color = Color.White, maxLines = 1, fontWeight = FontWeight.SemiBold
                                )
                                Text("${selectedPlaylistTracks.size} tracks", color = Color(0xFFAAA2B9), style = MaterialTheme.typography.labelSmall)
                            }
                            TextButton(onClick = {
                                audioPlaylists.firstOrNull { it.playlistId == selectedPlaylistId }?.let {
                                    renamePlaylistId = it.playlistId
                                    renamePlaylistName = it.name
                                }
                            }) { Text("Rename", color = Color(0xFFE9C77A)) }
                        }
                        if (selectedPlaylistTracks.isEmpty()) {
                            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                                Text("This playlist is empty.", color = Color(0xFFAAA2B9))
                            }
                        } else LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            itemsIndexed(selectedPlaylistTracks, key = { _, track -> track.videoId }) { trackIndex, track ->
                                Row(
                                    modifier = Modifier.fillMaxWidth()
                                        .background(Color(0xFF171320), RoundedCornerShape(16.dp))
                                        .clickable { playTracks(selectedPlaylistTracks, selectedPlaylistTracks.indexOfFirst { it.videoId == track.videoId }) }
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(track.title, color = Color.White, maxLines = 1)
                                        Text(track.artistName ?: "YouTube artist", color = Color(0xFFAAA2B9), maxLines = 1)
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Row {
                                            TextButton(
                                                enabled = trackIndex > 0,
                                                onClick = {
                                                    val id = selectedPlaylistId ?: return@TextButton
                                                    val reordered = selectedPlaylistTracks.toMutableList().apply {
                                                        add(trackIndex - 1, removeAt(trackIndex))
                                                    }
                                                    scope.launch {
                                                        try {
                                                            database.dao().replaceAudioPlaylistTracks(
                                                                id,
                                                                reordered.mapIndexed { index, item ->
                                                                    playlistTrackEntities.first { it.videoId == item.videoId }.copy(sortOrder = index)
                                                                }
                                                            )
                                                        } catch (cancelled: CancellationException) {
                                                            throw cancelled
                                                        } catch (failure: Exception) {
                                                            error = failure.localizedMessage?.takeIf(String::isNotBlank)
                                                                ?: "The playlist order could not be updated."
                                                        }
                                                    }
                                                }
                                            ) { Text("↑", color = Color(0xFFE9C77A)) }
                                            TextButton(
                                                enabled = trackIndex < selectedPlaylistTracks.lastIndex,
                                                onClick = {
                                                    val id = selectedPlaylistId ?: return@TextButton
                                                    val reordered = selectedPlaylistTracks.toMutableList().apply {
                                                        add(trackIndex + 1, removeAt(trackIndex))
                                                    }
                                                    scope.launch {
                                                        try {
                                                            database.dao().replaceAudioPlaylistTracks(
                                                                id,
                                                                reordered.mapIndexed { index, item ->
                                                                    playlistTrackEntities.first { it.videoId == item.videoId }.copy(sortOrder = index)
                                                                }
                                                            )
                                                        } catch (cancelled: CancellationException) {
                                                            throw cancelled
                                                        } catch (failure: Exception) {
                                                            error = failure.localizedMessage?.takeIf(String::isNotBlank)
                                                                ?: "The playlist order could not be updated."
                                                        }
                                                    }
                                                }
                                            ) { Text("↓", color = Color(0xFFE9C77A)) }
                                        }
                                        TextButton(onClick = {
                                            val id = selectedPlaylistId ?: return@TextButton
                                            scope.launch {
                                                try {
                                                    database.dao().removeAudioPlaylistTrack(id, track.videoId)
                                                    error = null
                                                } catch (cancelled: CancellationException) {
                                                    throw cancelled
                                                } catch (failure: Exception) {
                                                    error = failure.localizedMessage?.takeIf(String::isNotBlank)
                                                        ?: "The track could not be removed."
                                                }
                                            }
                                        }) { Text("Remove", color = Color(0xFFB9AEC8)) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            historyOpen -> {
                val totalListeningMs = historyEntities.sumOf { it.totalListeningMs.coerceAtLeast(0L) }
                val totalListeningMinutes = totalListeningMs / 60_000L
                val topTrack = historyEntities.maxByOrNull { it.playCount }
                Column(
                    Modifier.fillMaxWidth().background(Color(0xFF171320), RoundedCornerShape(18.dp)).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("YOUR LISTENING RECAP", color = Color(0xFFE9C77A), fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text("${historyEntities.size}", color = Color.White, style = MaterialTheme.typography.headlineSmall)
                            Text("Tracks", color = Color(0xFFAAA2B9), style = MaterialTheme.typography.labelSmall)
                        }
                        Column(Modifier.weight(1f)) {
                            Text("${totalListeningMinutes / 60}h ${totalListeningMinutes % 60}m", color = Color.White,
                                style = MaterialTheme.typography.headlineSmall)
                            Text("Listening time", color = Color(0xFFAAA2B9), style = MaterialTheme.typography.labelSmall)
                        }
                        Column(Modifier.weight(1f)) {
                            Text("${historyEntities.sumOf { it.playCount.coerceAtLeast(0) }}", color = Color.White,
                                style = MaterialTheme.typography.headlineSmall)
                            Text("Plays", color = Color(0xFFAAA2B9), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    if (topTrack != null) {
                        Text("MOST PLAYED · ${topTrack.title}", color = Color(0xFFB9AEC8),
                            style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text("Stored only on this device", color = Color(0xFF827A91), style = MaterialTheme.typography.labelSmall)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${historyTracks.size} recently played", color = Color(0xFFAAA2B9))
                    Spacer(Modifier.weight(1f))
                    TextButton(
                        onClick = { clearHistoryConfirm = true },
                        enabled = historyTracks.isNotEmpty()
                    ) { Text("Clear history", color = Color(0xFFB9AEC8)) }
                }
                if (historyTracks.isEmpty()) {
                    Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                        Text("Your listening history is empty.", color = Color(0xFFAAA2B9))
                    }
                } else LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(historyTracks, key = AudioTrack::videoId) { track ->
                        Row(
                            modifier = Modifier.fillMaxWidth()
                                .background(Color(0xFF171320), RoundedCornerShape(16.dp))
                                .clickable { playTracks(historyTracks, historyTracks.indexOfFirst { it.videoId == track.videoId }) }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(Icons.Default.MusicNote, contentDescription = null, tint = Color(0xFFE9C77A), modifier = Modifier.size(30.dp))
                            Column(Modifier.weight(1f)) {
                                Text(track.title, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(track.artistName ?: "YouTube artist", color = Color(0xFFAAA2B9), maxLines = 1)
                            }
                        }
                    }
                }
            }
            queueOpen -> {
                if (queuedTracks.isEmpty()) {
                    Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                        Text("Your listening queue is empty.", color = Color(0xFFAAA2B9))
                    }
                } else LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(queuedTracks, key = { _, track -> track.videoId }) { index, queued ->
                        val isCurrentTrack = queued.videoId == activeController?.currentMediaItem?.mediaId
                        Row(
                            modifier = Modifier.fillMaxWidth()
                                .background(Color(0xFF171320), RoundedCornerShape(16.dp))
                                .clickable { playTracks(queuedTracks, index) }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.MusicNote, contentDescription = null, tint = Color(0xFFE9C77A), modifier = Modifier.size(30.dp))
                            Column(Modifier.weight(1f)) {
                                Text(queued.title, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    (if (isCurrentTrack) "NOW PLAYING · " else "") + (queued.artistName ?: "YouTube artist"),
                                    color = if (isCurrentTrack) Color(0xFFE9C77A) else Color(0xFFAAA2B9),
                                    maxLines = 1
                                )
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                                TextButton(
                                    enabled = index > 0 && !isCurrentTrack,
                                    onClick = { moveQueuedTrack(index, index - 1) }
                                ) { Text("↑", color = if (index > 0 && !isCurrentTrack) Color(0xFFE9C77A) else Color(0xFF665B70)) }
                                TextButton(
                                    enabled = index < queuedTracks.lastIndex && !isCurrentTrack,
                                    onClick = { moveQueuedTrack(index, index + 1) }
                                ) { Text("↓", color = if (index < queuedTracks.lastIndex && !isCurrentTrack) Color(0xFFE9C77A) else Color(0xFF665B70)) }
                            }
                            TextButton(
                                enabled = !isCurrentTrack,
                                onClick = {
                                    scope.launch {
                                        try {
                                            audioQueueMutex.withLock {
                                                val remaining = database.dao().getAudioQueue()
                                                    .filterNot { it.videoId == queued.videoId }
                                                    .map { item ->
                                                        AudioTrack(item.videoId, item.title, item.artistName,
                                                            item.artistId, item.artworkUrl, item.durationMs, item.watchUrl)
                                                    }
                                                database.dao().replaceAudioQueue(remaining.mapIndexed { order, track ->
                                                    AudioQueueEntity(track.videoId, track.title, track.artistName, track.artistId,
                                                        track.artworkUrl, track.durationMs, track.watchUrl, order)
                                                })
                                                onQueueChanged(remaining)
                                            }
                                        } catch (cancelled: CancellationException) {
                                            throw cancelled
                                        } catch (exception: Exception) {
                                            error = exception.localizedMessage?.takeIf(String::isNotBlank)
                                                ?: "The track could not be removed from the audio queue."
                                        }
                                    }
                                }
                            ) { Text("Remove", color = Color(0xFFB9AEC8)) }
                        }
                    }
                }
            }
            libraryOpen -> {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        Modifier.fillMaxWidth().background(Color(0xFF171320), RoundedCornerShape(16.dp)).padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf("saved" to "Songs", "artists" to "Artists", "lyrics" to "Lyrics").forEach { (mode, label) ->
                            FilterChip(
                                selected = libraryMode == mode,
                                onClick = { libraryMode = mode },
                                label = { Text(label) }
                            )
                        }
                    }
                    when (libraryMode) {
                        "lyrics" -> {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = lyricsSearchQuery,
                                    onValueChange = { lyricsSearchQuery = it },
                                    modifier = Modifier.weight(1f),
                                    singleLine = true,
                                    label = { Text("Search cached lyric lines") }
                                )
                                TextButton(onClick = ::searchCachedLyrics, enabled = !lyricsSearchLoading) {
                                    Text(if (lyricsSearchLoading) "…" else "SEARCH", color = Color(0xFFE9C77A))
                                }
                            }
                            if (lyricsSearchError != null) {
                                Text(lyricsSearchError.orEmpty(), color = Color(0xFFFF8A80), style = MaterialTheme.typography.bodySmall)
                            }
                            if (lyricsSearchResults.isEmpty() && !lyricsSearchLoading && lyricsSearchError == null) {
                                Text(
                                    if (lyricsSearchQuery.isBlank()) "Search lyrics already cached on this device. No listening history is uploaded."
                                    else "No cached lyric lines matched. Search only covers lyrics already stored on this device.",
                                    color = Color(0xFFAAA2B9)
                                )
                            }
                            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(lyricsSearchResults, key = LyricsSearchResult::videoId) { result ->
                                    Row(
                                        Modifier.fillMaxWidth().background(Color(0xFF171320), RoundedCornerShape(16.dp))
                                            .clickable {
                                                playTracks(
                                                    listOf(AudioTrack(result.videoId, result.trackName, result.artistName, null, null, null,
                                                        "https://www.youtube.com/watch?v=" + result.videoId)), 0
                                                )
                                            }.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            Text(result.trackName, color = Color.White, maxLines = 1)
                                            Text(result.artistName, color = Color(0xFFAAA2B9), maxLines = 1)
                                            Text(result.matchedLine, color = Color(0xFFE9C77A), maxLines = 2,
                                                style = MaterialTheme.typography.bodySmall)
                                        }
                                        Icon(Icons.Default.Search, contentDescription = "Play matching track", tint = Color(0xFFE9C77A))
                                    }
                                }
                            }
                        }
                        "artists" -> {
                            val artistGroups = savedTracks
                                .filter { !it.artistName.isNullOrBlank() }
                                .groupBy { it.artistName!!.trim() }
                                .toList()
                                .sortedWith(compareBy<Pair<String, List<AudioLibraryEntity>>, String>(
                                    String.CASE_INSENSITIVE_ORDER
                                ) { it.first })
                            if (artistGroups.isEmpty()) {
                                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                                    Text("Save music to build your artist collections.", color = Color(0xFFAAA2B9))
                                }
                            } else {
                                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(artistGroups, key = { it.first }) { (artistName, artistTracks) ->
                                        Row(
                                            Modifier.fillMaxWidth().background(Color(0xFF171320), RoundedCornerShape(16.dp))
                                                .clickable {
                                                    savedLibraryQuery = artistName
                                                    libraryMode = "saved"
                                                }.padding(14.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Icon(Icons.Default.MusicNote, contentDescription = null, tint = Color(0xFFE9C77A), modifier = Modifier.size(34.dp))
                                            Column(Modifier.weight(1f)) {
                                                Text(artistName, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text("${artistTracks.size} saved ${if (artistTracks.size == 1) "song" else "songs"}",
                                                    color = Color(0xFFAAA2B9), style = MaterialTheme.typography.labelSmall)
                                            }
                                            Text("VIEW", color = Color(0xFFE9C77A), style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }
                            }
                        }
                        else -> {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = savedLibraryQuery,
                                    onValueChange = { savedLibraryQuery = it },
                                    modifier = Modifier.weight(1f),
                                    singleLine = true,
                                    label = { Text("Filter saved songs") }
                                )
                                TextButton(onClick = { clearLibraryConfirm = true }, enabled = savedTracks.isNotEmpty()) {
                                    Text("Clear all", color = Color(0xFFFF8A80))
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf("recent" to "Recently saved", "title" to "Title", "artist" to "Artist").forEach { (key, label) ->
                                    FilterChip(
                                        selected = savedLibrarySort == key,
                                        onClick = { savedLibrarySort = key },
                                        label = { Text(label) }
                                    )
                                }
                            }
                            if (visibleSavedTracks.isEmpty()) {
                                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                                    Text(
                                        if (savedTracks.isEmpty()) "Songs you save will live here."
                                        else "No saved songs match this filter.",
                                        color = Color(0xFFAAA2B9)
                                    )
                                }
                            } else LazyColumn(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(visibleSavedTracks, key = AudioLibraryEntity::videoId) { saved ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth().background(Color(0xFF171320), RoundedCornerShape(16.dp))
                                            .clickable {
                                                val playable = visibleSavedTracks.map {
                                                    AudioTrack(it.videoId, it.title, it.artistName, it.artistId, it.artworkUrl, it.durationMs, it.watchUrl)
                                                }
                                                playTracks(playable, visibleSavedTracks.indexOfFirst { it.videoId == saved.videoId })
                                            }
                                            .padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Icon(Icons.Default.MusicNote, contentDescription = null, tint = Color(0xFFE9C77A), modifier = Modifier.size(36.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(saved.title, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(saved.artistName ?: "YouTube artist", color = Color(0xFFAAA2B9), maxLines = 1)
                                        }
                                        IconButton(onClick = {
                                            scope.launch {
                                                runCatching { database.dao().removeAudioTrack(saved.videoId) }
                                                    .onFailure { error = it.localizedMessage ?: "Couldn't remove this saved song." }
                                            }
                                        }) {
                                            Icon(Icons.Default.Favorite, contentDescription = "Remove from library", tint = Color(0xFFE9C77A))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            activeArtist != null -> {
                Column(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = ::closeArtistDetail) {
                            Text("← Artists", color = Color(0xFFE9C77A))
                        }
                        Spacer(Modifier.weight(1f))
                        TextButton(
                            onClick = { if (artistTracks.isNotEmpty()) playTracks(artistTracks, 0) },
                            enabled = artistTracks.isNotEmpty()
                        ) { Text("Play all", color = Color(0xFFE9C77A)) }
                    }
                    Text(activeArtist?.name.orEmpty(), color = Color.White,
                        style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                    Text("Artist catalogue · YouTube", color = Color(0xFFAAA2B9),
                        style = MaterialTheme.typography.bodySmall)
                    when {
                        artistLoading && artistTracks.isEmpty() -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = Color(0xFFE9C77A))
                        }
                        error != null && artistTracks.isEmpty() -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                            Text(error.orEmpty(), color = Color(0xFFC7BED4))
                        }
                        artistTracks.isEmpty() -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                            Text("No public tracks are available for this artist.", color = Color(0xFFAAA2B9))
                        }
                        else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(artistTracks, key = AudioTrack::videoId) { track ->
                                Row(
                                    Modifier.fillMaxWidth().background(Color(0xFF171320), RoundedCornerShape(14.dp))
                                        .clickable { playTracks(artistTracks, artistTracks.indexOfFirst { it.videoId == track.videoId }) }
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(Icons.Default.MusicNote, contentDescription = null,
                                        tint = Color(0xFFE9C77A), modifier = Modifier.size(34.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(track.title, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(track.artistName ?: activeArtist?.name.orEmpty(), color = Color(0xFFAAA2B9),
                                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                                            style = MaterialTheme.typography.bodySmall)
                                    }
                                    IconButton(onClick = { trackToAdd = track; newPlaylistName = "" }) {
                                        Icon(Icons.Default.MusicNote, contentDescription = "Add to playlist", tint = Color(0xFFB9AEC8))
                                    }
                                }
                            }
                            if (artistContinuation != null) item {
                                TextButton(onClick = ::loadMoreArtistTracks, enabled = !loadingMore,
                                    modifier = Modifier.fillMaxWidth()) {
                                    Text(if (loadingMore) "Loading…" else "Load more tracks", color = Color(0xFFE9C77A))
                                }
                            }
                        }
                    }
                }
            }
            loading -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Color(0xFFE9C77A))
            }
            error != null -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Text(error.orEmpty(), color = Color(0xFFC7BED4), style = MaterialTheme.typography.bodyMedium)
            }
            searchCategory == "artists" && searched -> LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(artists, key = AudioArtist::id) { artist ->
                    Row(
                        modifier = Modifier.fillMaxWidth()
                            .background(Color(0xFF171320), RoundedCornerShape(16.dp))
                            .clickable { openArtist(artist) }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        AudioArtwork(artist.artworkUrl, Modifier.size(48.dp))
                        Column(Modifier.weight(1f)) {
                            Text(artist.name, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("YouTube Music artist", color = Color(0xFFAAA2B9), style = MaterialTheme.typography.bodySmall)
                        }
                        TextButton(onClick = { openArtist(artist) }) {
                            Text("Explore", color = Color(0xFFE9C77A))
                        }
                    }
                }
                if (continuation != null) item {
                    TextButton(onClick = ::loadMore, enabled = !loadingMore, modifier = Modifier.fillMaxWidth()) {
                        Text(if (loadingMore) "Loading…" else "Load more artists", color = Color(0xFFE9C77A))
                    }
                }
            }
            (searchCategory == "albums" || searchCategory == "playlists") && searched -> LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(collections, key = AudioPlaylist::id) { collection ->
                    Row(
                        modifier = Modifier.fillMaxWidth()
                            .background(Color(0xFF171320), RoundedCornerShape(16.dp))
                            .clickable { openCollection(collection) }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        AudioArtwork(collection.artworkUrl, Modifier.size(48.dp))
                        Column(Modifier.weight(1f)) {
                            Text(collection.title, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(collection.creatorName ?: if (searchCategory == "albums") "YouTube Music album" else "YouTube Music playlist",
                                color = Color(0xFFAAA2B9), style = MaterialTheme.typography.bodySmall)
                        }
                        TextButton(onClick = { openCollection(collection) }) {
                            Text("Open", color = Color(0xFFE9C77A))
                        }
                    }
                }
                if (continuation != null) item {
                    TextButton(onClick = ::loadMore, enabled = !loadingMore, modifier = Modifier.fillMaxWidth()) {
                        Text(if (loadingMore) "Loading…" else "Load more", color = Color(0xFFE9C77A))
                    }
                }
            }
            !searched -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Default.MusicNote, contentDescription = null, tint = Color(0xFFE9C77A),
                        modifier = Modifier.size(42.dp))
                    Text("Find the music you came for.", color = Color(0xFFD9D1E4),
                        style = MaterialTheme.typography.titleMedium)
                    Text("Search YouTube Music to start listening.", color = Color(0xFF8F879E),
                        style = MaterialTheme.typography.bodySmall)
                }
            }
            else -> LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(tracks, key = AudioTrack::videoId) { track ->
                    Row(
                        modifier = Modifier.fillMaxWidth()
                            .background(Color(0xFF171320), RoundedCornerShape(16.dp))
                            .clickable {
                                playTracks(tracks, tracks.indexOfFirst { it.videoId == track.videoId })
                            }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        AudioArtwork(track.artworkUrl, Modifier.size(52.dp))
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(track.title, color = Color.White, maxLines = 1,
                                overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                            Text(track.artistName ?: "YouTube artist", color = Color(0xFFAAA2B9),
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodySmall)
                        }
                        IconButton(onClick = { trackToAdd = track; newPlaylistName = "" }) {
                            Icon(Icons.Default.MusicNote, contentDescription = "Add to playlist", tint = Color(0xFFB9AEC8))
                        }
                        IconButton(onClick = { enqueueTrack(track) }) {
                            Icon(Icons.Default.MusicNote, contentDescription = "Add to queue", tint = Color(0xFFB9AEC8))
                        }
                        IconButton(onClick = {
                            scope.launch {
                                if (track.videoId in savedIds) database.dao().removeAudioTrack(track.videoId)
                                else database.dao().saveAudioTrack(AudioLibraryEntity(
                                    videoId = track.videoId, title = track.title, artistName = track.artistName,
                                    artistId = track.artistId, artworkUrl = track.artworkUrl, durationMs = track.durationMs,
                                    watchUrl = track.watchUrl, savedAt = System.currentTimeMillis()
                                ))
                            }
                        }) {
                            Icon(if (track.videoId in savedIds) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                contentDescription = if (track.videoId in savedIds) "Remove from library" else "Save to library",
                                tint = Color(0xFFE9C77A))
                        }
                    }
                }
                if (continuation != null) {
                    item {
                        TextButton(
                            onClick = ::loadMore,
                            enabled = !loadingMore,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
                        ) {
                            if (loadingMore) CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = Color(0xFFE9C77A),
                                strokeWidth = 2.dp
                            ) else Text("Load more songs", color = Color(0xFFE9C77A))
                        }
                    }
                }
                item { Spacer(Modifier.height(24.dp)) }
            }
        }

        val playingTitle = activeController?.mediaMetadata?.title?.toString()
            ?.takeIf(String::isNotBlank)
        val playingArtist = activeController?.mediaMetadata?.artist?.toString()
            ?.takeIf(String::isNotBlank)

        fun loadLyrics() {
            val title = playingTitle ?: return
            val artist = playingArtist
            // Read duration from the newly transitioned Media3 item directly.
            // The 500 ms UI ticker may still hold the previous song's duration.
            val duration = activeController?.duration?.takeIf { it > 0L }
            val requestedMediaId = activeController?.currentMediaItem?.mediaId ?: return
            lyricsLoadJob?.cancel()
            lyricsLoadJob = scope.launch {
                lyricsLoading = true
                lyricsError = null
                lyricsDocument = null
                try {
                    val cached = database.dao().getLyricsCache(requestedMediaId)
                    if (cached != null) {
                        val cachedDocument = lyricsRepository.parseCachedLyrics(
                            cached.trackName, cached.artistName, cached.rawLyrics,
                            cached.provider, cached.isSynced
                        )
                        if (cachedDocument != null && activeController?.currentMediaItem?.mediaId == requestedMediaId) {
                            lyricsDocument = cachedDocument
                            lyricOffsetMs = cached.userOffsetMs.coerceIn(-500L, 500L)
                        }
                    }
                    val result = lyricsRepository.findLyrics(title, artist, duration, videoId = requestedMediaId)
                    // A slow response for the previous song must never overwrite the
                    // lyrics panel after the MediaSession has advanced to another item.
                    if (activeController?.currentMediaItem?.mediaId == requestedMediaId) {
                        if (result != null) {
                            lyricsDocument = result
                            lyricsError = null
                            database.dao().replaceLyricsSearchLines(requestedMediaId, result.lines.map { it.text })
                            result.rawLyrics?.takeIf(String::isNotBlank)?.let { raw ->
                                database.dao().saveLyricsCache(
                                    LyricsCacheEntity(
                                        videoId = requestedMediaId,
                                        trackName = result.trackName,
                                        artistName = result.artistName,
                                        rawLyrics = raw,
                                        provider = result.provider,
                                        isSynced = result.isSynced,
                                        userOffsetMs = lyricOffsetMs.coerceIn(-500L, 500L)
                                    )
                                )
                            }
                        } else if (lyricsDocument == null) {
                            lyricsError = "No matching lyrics were found for this track."
                        }
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    if (activeController?.currentMediaItem?.mediaId == requestedMediaId && lyricsDocument == null) {
                        lyricsError = failure.localizedMessage?.takeIf(String::isNotBlank)
                            ?: "Lyrics could not be retrieved."
                    }
                } finally {
                    if (activeController?.currentMediaItem?.mediaId == requestedMediaId) {
                        lyricsLoading = false
                    }
                }
            }
        }

        // Lyrics are a first-class part of Swarlyx playback: fetch them automatically
        // whenever the MediaSession advances, without sending listening history or IDs.
        LaunchedEffect(currentMediaId, playingTitle, playingArtist) {
            if (!currentMediaId.isNullOrBlank() && !playingTitle.isNullOrBlank()) {
                loadLyrics()
            }
        }

        val activeLyricIndex = lyricsDocument?.let { document ->
            LyricsTimeline.activeLineIndex(document.lines, positionMs, lyricOffsetMs)
        } ?: -1
        LaunchedEffect(activeLyricIndex, nowPlayingOpen) {
            if (nowPlayingOpen && activeLyricIndex >= 0) {
                lyricsListState.animateScrollToItem(activeLyricIndex)
            }
        }
        if (activeController?.currentMediaItem != null) {
            Surface(
                modifier = Modifier.fillMaxWidth().clickable(onClick = ::openNowPlaying),
                color = Color(0xFF21172E),
                shape = RoundedCornerShape(18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(Icons.Default.MusicNote, contentDescription = null,
                        tint = Color(0xFFE9C77A), modifier = Modifier.size(34.dp))
                    Column(Modifier.weight(1f)) {
                        Text(playingTitle ?: "Now playing", color = Color.White,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                            fontWeight = FontWeight.SemiBold)
                        Text(playingArtist ?: "YouTube audio", color = Color(0xFFAAA2B9),
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodySmall)
                    }
                    IconButton(onClick = {
                        if (activeController.isPlaying) activeController.pause() else activeController.play()
                    }) {
                        Icon(if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = Color(0xFFE9C77A))
                    }
                }
            }
        }
        if (clearHistoryConfirm) {
            AlertDialog(
                onDismissRequest = { clearHistoryConfirm = false },
                containerColor = Color(0xFF171120),
                title = { Text("Clear listening history?", color = Color.White) },
                text = { Text("This removes Swarlyx's local listening history from this device.", color = Color(0xFFB9AEC8)) },
                confirmButton = {
                    TextButton(onClick = {
                        scope.launch { database.dao().clearAudioHistory() }
                        clearHistoryConfirm = false
                    }) { Text("Clear", color = Color(0xFFE9C77A)) }
                },
                dismissButton = {
                    TextButton(onClick = { clearHistoryConfirm = false }) {
                        Text("Cancel", color = Color(0xFFB9AEC8))
                    }
                }
            )
        }

        if (clearLibraryConfirm) {
        AlertDialog(
            onDismissRequest = { clearLibraryConfirm = false },
            title = { Text("Clear saved music?") },
            text = { Text("This removes all saved songs from your Swarlyx library. Your playlists and listening history stay untouched.") },
            confirmButton = {
                TextButton(onClick = {
                    clearLibraryConfirm = false
                    scope.launch {
                        try {
                            database.dao().clearAudioLibrary()
                            savedLibraryQuery = ""
                            error = null
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (failure: Exception) {
                            error = failure.localizedMessage?.takeIf(String::isNotBlank)
                                ?: "The library could not be cleared."
                        }
                    }
                }) { Text("Clear library", color = Color(0xFFFF8A80)) }
            },
            dismissButton = {
                TextButton(onClick = { clearLibraryConfirm = false }) { Text("Cancel") }
            }
        )
    }

    if (renamePlaylistId != null) {
            AlertDialog(
                onDismissRequest = { renamePlaylistId = null },
                containerColor = Color(0xFF171120),
                title = { Text("Rename playlist", color = Color.White) },
                text = {
                    OutlinedTextField(
                        value = renamePlaylistName,
                        onValueChange = { renamePlaylistName = it.take(80) },
                        singleLine = true,
                        label = { Text("New playlist name") }
                    )
                },
                confirmButton = {
                    TextButton(enabled = renamePlaylistName.isNotBlank(), onClick = {
                        val id = renamePlaylistId ?: return@TextButton
                        val name = renamePlaylistName.trim().take(80)
                        scope.launch {
                            try {
                                database.dao().renameAudioPlaylist(id, name)
                                error = null
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (failure: Exception) {
                                error = failure.localizedMessage?.takeIf(String::isNotBlank)
                                    ?: "The playlist name could not be updated."
                            }
                        }
                        renamePlaylistId = null
                    }) { Text("Save", color = Color(0xFFE9C77A)) }
                },
                dismissButton = {
                    TextButton(onClick = { renamePlaylistId = null }) {
                        Text("Cancel", color = Color(0xFFB9AEC8))
                    }
                }
            )
        }

        if (createPlaylistOpen) {
            AlertDialog(
                onDismissRequest = { createPlaylistOpen = false },
                containerColor = Color(0xFF171120),
                title = { Text("Create playlist", color = Color.White) },
                text = {
                    OutlinedTextField(
                        value = newPlaylistName,
                        onValueChange = { newPlaylistName = it.take(80) },
                        singleLine = true,
                        label = { Text("Playlist name") }
                    )
                },
                confirmButton = {
                    TextButton(enabled = newPlaylistName.isNotBlank(), onClick = {
                        val name = newPlaylistName.trim()
                        scope.launch {
                            database.dao().createAudioPlaylist(
                                AudioPlaylistEntity(java.util.UUID.randomUUID().toString(), name, System.currentTimeMillis())
                            )
                        }
                        createPlaylistOpen = false
                    }) { Text("Create", color = Color(0xFFE9C77A)) }
                },
                dismissButton = {
                    TextButton(onClick = { createPlaylistOpen = false }) { Text("Cancel", color = Color(0xFFB9AEC8)) }
                }
            )
        }

        if (trackToAdd != null) {
            AlertDialog(
                onDismissRequest = { trackToAdd = null },
                containerColor = Color(0xFF171120),
                title = { Text("Add to playlist", color = Color.White) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(trackToAdd?.title.orEmpty(), color = Color(0xFFB9AEC8), maxLines = 1)
                        OutlinedTextField(
                            value = newPlaylistName,
                            onValueChange = { newPlaylistName = it },
                            singleLine = true,
                            label = { Text("New playlist name") }
                        )
                        TextButton(
                            enabled = newPlaylistName.isNotBlank(),
                            onClick = {
                                val name = newPlaylistName.trim()
                                val track = trackToAdd ?: return@TextButton
                                scope.launch {
                                    try {
                                        val id = java.util.UUID.randomUUID().toString()
                                        database.dao().createAudioPlaylistWithTrack(
                                            AudioPlaylistEntity(id, name, System.currentTimeMillis()),
                                            AudioPlaylistTrackEntity(
                                                playlistId = id, videoId = track.videoId, title = track.title,
                                                artistName = track.artistName, artistId = track.artistId,
                                                artworkUrl = track.artworkUrl, durationMs = track.durationMs,
                                                watchUrl = track.watchUrl, sortOrder = 0
                                            )
                                        )
                                        trackToAdd = null
                                        error = null
                                    } catch (cancelled: CancellationException) {
                                        throw cancelled
                                    } catch (exception: Exception) {
                                        error = exception.localizedMessage?.takeIf(String::isNotBlank)
                                            ?: "The playlist could not be created with this track."
                                    }
                                }
                            }
                        ) { Text("Create and add", color = Color(0xFFE9C77A)) }
                        audioPlaylists.forEach { playlist ->
                            TextButton(onClick = {
                                trackToAdd?.let { addTrackToPlaylist(playlist.playlistId, it) }
                            }) {
                                Text(playlist.name, color = Color(0xFFDDD4E8))
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { trackToAdd = null }) { Text("Close", color = Color(0xFFB9AEC8)) }
                }
            )
        }

        if (nowPlayingOpen && activeController?.currentMediaItem != null) {
            // Prefer Activity-owned identity; MediaController metadata can lag
            // briefly while the service swaps or transitions MediaItems.
            val liveTrackId = currentTrackId
                ?: activeController.currentMediaItem?.mediaId
            AlertDialog(
                onDismissRequest = ::closeNowPlaying,
                containerColor = Color(0xFF171120),
                title = {
                    Text(playingTitle ?: "Now playing", color = Color.White,
                        style = MaterialTheme.typography.titleLarge)
                },
                text = {
                    Column(
                        modifier = Modifier.heightIn(max = 560.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier.fillMaxWidth()
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(Color(0xFF3B294B), Color(0xFF21172E), Color(0xFF171120))
                                        ),
                                        RoundedCornerShape(26.dp)
                                    )
                                    .padding(vertical = 18.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                AudioArtwork(
                                    activeController.currentMediaItem?.mediaMetadata?.artworkUri?.toString(),
                                    Modifier.size(208.dp)
                                )
                            }
                            Text("NOW PLAYING · SWARLYX", color = Color(0xFFE9C77A),
                                style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            Text(playingTitle ?: "Now playing", color = Color.White,
                                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                                maxLines = 2, overflow = TextOverflow.Ellipsis,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                            Text(playingArtist ?: "YouTube Music", color = Color(0xFFB9AEC8),
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                            SwarlyxAudioPulse(isPlaying = isPlaying)
                        }
                        if (durationMs > 0L) {
                            Slider(
                                value = (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f),
                                onValueChange = { fraction ->
                                    val target = (fraction * durationMs).toLong()
                                    activeController.seekTo(target)
                                    positionMs = target
                                },
                                colors = androidx.compose.material3.SliderDefaults.colors(
                                    thumbColor = Color(0xFFFFD36E),
                                    activeTrackColor = Color(0xFFE9C77A),
                                    inactiveTrackColor = Color(0xFF51445F)
                                )
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(formatSwarlyxTime(positionMs), color = Color(0xFFAAA2B9),
                                    style = MaterialTheme.typography.labelSmall)
                                Spacer(Modifier.weight(1f))
                                Text(formatSwarlyxTime(durationMs), color = Color(0xFFAAA2B9),
                                    style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        Text("SOUND PROFILE · DEVICE DSP", color = Color(0xFFE9C77A),
                            style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            AudioEnginePreset.entries.forEach { preset ->
                                FilterChip(
                                    selected = !customEqActive && audioEnginePreset == preset,
                                    onClick = {
                                        audioEnginePreset = preset
                                        customEqActive = false
                                        customEqGains = List(10) { 0 }
                                        PlaybackCommands.setAudioEnginePreset(context, preset)
                                    },
                                    label = { Text(preset.title) }
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = { customEqExpanded = !customEqExpanded }) {
                                Text(if (customEqExpanded) "Hide custom EQ" else "Open custom 10-band EQ",
                                    color = Color(0xFFE9C77A))
                            }
                            Spacer(Modifier.weight(1f))
                            Text(if (customEqActive) "Custom" else audioEnginePreset.title,
                                color = Color(0xFFB9AEC8), style = MaterialTheme.typography.bodySmall)
                        }
                        Text(
                            dspCapabilityLabel,
                            color = Color(0xFF8F879E),
                            style = MaterialTheme.typography.labelSmall
                        )
                        if (customEqExpanded) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                listOf("31 Hz", "62 Hz", "125 Hz", "250 Hz", "500 Hz", "1 kHz", "2 kHz", "4 kHz", "8 kHz", "16 kHz").forEachIndexed { index, label ->
                                    Column {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(label, color = Color(0xFFB9AEC8),
                                                style = MaterialTheme.typography.labelSmall)
                                            Spacer(Modifier.weight(1f))
                                            Text("%+.1f dB".format(customEqGains[index] / 100.0),
                                                color = Color(0xFFE9C77A),
                                                style = MaterialTheme.typography.labelSmall)
                                        }
                                        Slider(
                                            value = customEqGains[index] / 100f,
                                            onValueChange = { value ->
                                                val updated = customEqGains.toMutableList()
                                                updated[index] = (value * 100f).toInt().coerceIn(-600, 600)
                                                customEqGains = updated
                                            },
                                            onValueChangeFinished = {
                                                customEqActive = true
                                                PlaybackCommands.setCustomEqualizer(context, customEqGains)
                                            },
                                            valueRange = -6f..6f
                                        )
                                    }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    TextButton(onClick = {
                                        customEqGains = List(10) { 0 }
                                        customEqActive = true
                                        PlaybackCommands.setCustomEqualizer(context, customEqGains)
                                    }) {
                                        Text("RESET BANDS", color = Color(0xFFE9C77A))
                                    }
                                    Spacer(Modifier.weight(1f))
                                    Text("±6 dB", color = Color(0xFF8F879E),
                                        style = MaterialTheme.typography.labelSmall)
                                }
                                Text("Custom bands replace the selected profile's EQ and enhancement effects.",
                                    color = Color(0xFF8F879E), style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        Text("PREAMP · HEADROOM", color = Color(0xFFE9C77A),
                            style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Preamp attenuation", color = Color(0xFFB9AEC8),
                                style = MaterialTheme.typography.bodySmall)
                            Spacer(Modifier.weight(1f))
                            Text("%+.1f dB".format(preampMillibels / 100.0),
                                color = Color(0xFFE9C77A), style = MaterialTheme.typography.labelSmall)
                        }
                        Slider(
                            value = preampMillibels / 100f,
                            onValueChange = { value ->
                                preampMillibels = (value * 100f).toInt().coerceIn(-1_200, 0)
                            },
                            onValueChangeFinished = {
                                PlaybackCommands.setAudioPreamp(context, preampMillibels)
                            },
                            valueRange = -12f..0f
                        )
                        Text("Attenuation is applied after automatic EQ peak compensation. It only affects Swarlyx audio.",
                            color = Color(0xFF8F879E), style = MaterialTheme.typography.labelSmall)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("LYRICS", color = Color(0xFFE9C77A),
                                style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.weight(1f))
                            Text(
                                when {
                                    lyricsLoading -> "Finding automatically…"
                                    lyricsDocument?.isSynced == true -> "SYNCED"
                                    lyricsDocument != null -> "PLAIN TEXT"
                                    lyricsError != null -> "UNAVAILABLE"
                                    else -> "AUTO"
                                },
                                color = Color(0xFFAAA2B9), style = MaterialTheme.typography.labelSmall
                            )
                            if (lyricsDocument != null || lyricsLoading) {
                                TextButton(onClick = ::openImmersiveLyrics) {
                                    Text("FULL SCREEN", color = Color(0xFFE9C77A))
                                }
                            }
                            if (lyricsError != null && !lyricsLoading) {
                                TextButton(onClick = ::loadLyrics) {
                                    Text("Retry", color = Color(0xFFE9C77A))
                                }
                            }
                        }
                        if (lyricsDocument != null) {
                            Text(
                                if (lyricsDocument!!.isSynced) "FOLLOWING THE SONG" else "LYRICS",
                                color = Color(0xFF8F879E), style = MaterialTheme.typography.labelSmall
                            )
                            if (lyricsDocument!!.provider.startsWith("Better Lyrics")) {
                                TextButton(onClick = { uriHandler.openUri("https://github.com/better-lyrics/better-lyrics") }) {
                                    Text("SOURCE CREDIT · BETTER LYRICS", color = Color(0xFFE9C77A),
                                        style = MaterialTheme.typography.labelSmall)
                                }
                            }
                            LazyColumn(
                                state = lyricsListState,
                                modifier = Modifier.fillMaxWidth().heightIn(max = 240.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                itemsIndexed(lyricsDocument!!.lines) { index, line ->
                                    val lineIsActive = lyricsDocument!!.isSynced && index == activeLyricIndex
                                    val activeWordIndex = LyricsTimeline.activeWordIndex(line, positionMs, lyricOffsetMs)
                                    val lyricText = buildAnnotatedString {
                                        if (line.words.isNotEmpty()) {
                                            line.words.forEachIndexed { wordIndex, word ->
                                                withStyle(
                                                    SpanStyle(
                                                        color = if (lineIsActive && wordIndex == activeWordIndex)
                                                            Color(0xFFFFD36E)
                                                        else if (lineIsActive) Color(0xFFFFE6AE)
                                                        else Color(0xFFB9AEC8),
                                                        fontWeight = if (lineIsActive && wordIndex == activeWordIndex)
                                                            FontWeight.ExtraBold
                                                        else if (lineIsActive) FontWeight.Bold
                                                        else FontWeight.Normal
                                                    )
                                                ) { append(word.text) }
                                            }
                                        } else {
                                            withStyle(
                                                SpanStyle(
                                                    color = if (lineIsActive) Color(0xFFFFE6AE) else Color(0xFFB9AEC8),
                                                    fontWeight = if (lineIsActive) FontWeight.Bold else FontWeight.Normal
                                                )
                                            ) { append(line.text) }
                                        }
                                    }
                                    Text(lyricText, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        } else if (lyricsLoading) {
                            Text("Looking for lyrics while your music plays.",
                                color = Color(0xFFAAA2B9), style = MaterialTheme.typography.bodySmall)
                        } else if (lyricsError != null) {
                            Text(lyricsError!!, color = Color(0xFFAAA2B9),
                                style = MaterialTheme.typography.bodySmall)
                        }
                        Text("Playing through Swarlyx's shared media session.",
                            color = Color(0xFF8F879E), style = MaterialTheme.typography.bodySmall)
                        val radioSeed = queuedTracks.firstOrNull {
                            it.videoId == activeController.currentMediaItem?.mediaId
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(
                                enabled = radioSeed != null && !radioLoading,
                                onClick = { radioSeed?.let(::startRadio) }
                            ) {
                                if (radioLoading) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(14.dp),
                                        strokeWidth = 2.dp,
                                        color = Color(0xFFE9C77A)
                                    )
                                    Spacer(Modifier.size(8.dp))
                                }
                                Text(
                                    if (radioLoading) "BUILDING RADIO…" else "START SIMILAR-SONG RADIO",
                                    color = Color(0xFFE9C77A),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        radioMessage?.let {
                            Text(it, color = Color(0xFFAAA2B9), style = MaterialTheme.typography.bodySmall)
                        }
                        val queueCurrentIndex = queuedTracks.indexOfFirst {
                            it.videoId == liveTrackId
                        }
                        val upNextIndex = AudioQueuePolicy.nextIndex(
                            queueSize = queuedTracks.size,
                            currentIndex = queueCurrentIndex,
                            repeatMode = repeatMode,
                            shuffleOrder = shuffleOrder.takeIf { shuffleEnabled }
                        )
                        Text("UP NEXT", color = Color(0xFFE9C77A),
                            style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        if (upNextIndex != null && upNextIndex in queuedTracks.indices) {
                            val nextTrack = queuedTracks[upNextIndex]
                            Row(
                                modifier = Modifier.fillMaxWidth()
                                    .background(Color(0xFF21172E), RoundedCornerShape(14.dp))
                                    .clickable { playTracks(queuedTracks, upNextIndex) }
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                AudioArtwork(nextTrack.artworkUrl, Modifier.size(48.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(nextTrack.title, color = Color.White, maxLines = 1,
                                        overflow = TextOverflow.Ellipsis)
                                    Text(nextTrack.artistName ?: "YouTube Music",
                                        color = Color(0xFFAAA2B9), style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Text("PLAY NEXT", color = Color(0xFFE9C77A),
                                    style = MaterialTheme.typography.labelSmall)
                            }
                        } else {
                            Text("Your queue is clear. Add tracks to build what plays next.",
                                color = Color(0xFFAAA2B9), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                },
                confirmButton = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = { onShuffleChange(!shuffleEnabled) }) {
                                Text(if (shuffleEnabled) "Shuffle: On" else "Shuffle: Off",
                                    color = if (shuffleEnabled) Color(0xFFE9C77A) else Color(0xFFB9AEC8))
                            }
                            Spacer(Modifier.weight(1f))
                            TextButton(onClick = {
                                onRepeatModeChange(
                                    when (repeatMode) {
                                        AudioRepeatMode.OFF -> AudioRepeatMode.ALL
                                        AudioRepeatMode.ALL -> AudioRepeatMode.ONE
                                        AudioRepeatMode.ONE -> AudioRepeatMode.OFF
                                    }
                                )
                            }) {
                                Text(
                                    when (repeatMode) {
                                        AudioRepeatMode.OFF -> "Repeat: Off"
                                        AudioRepeatMode.ALL -> "Repeat: All"
                                        AudioRepeatMode.ONE -> "Repeat: One"
                                    },
                                    color = if (repeatMode == AudioRepeatMode.OFF) Color(0xFFB9AEC8) else Color(0xFFE9C77A)
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val currentIndex = queuedTracks.indexOfFirst {
                                it.videoId == liveTrackId
                            }
                            val activeShuffleOrder = shuffleOrder.takeIf { shuffleEnabled }
                            val previousIndex = AudioQueuePolicy.previousIndex(
                                queueSize = queuedTracks.size,
                                currentIndex = currentIndex,
                                currentPositionMs = activeController.currentPosition,
                                shuffleOrder = activeShuffleOrder
                            )
                            val nextIndex = AudioQueuePolicy.nextIndex(
                                queueSize = queuedTracks.size,
                                currentIndex = currentIndex,
                                repeatMode = repeatMode,
                                shuffleOrder = activeShuffleOrder
                            )
                            IconButton(
                                enabled = previousIndex != null,
                                onClick = {
                                    if (previousIndex == currentIndex) activeController.seekTo(0L)
                                    else previousIndex?.let { playTracks(queuedTracks, it) }
                                }
                            ) {
                                Text("⏮", color = if (previousIndex != null) Color(0xFFE8DFF0) else Color(0xFF665B70),
                                    style = MaterialTheme.typography.titleLarge)
                            }
                            androidx.compose.material3.FilledIconButton(
                                onClick = {
                                    if (activeController.isPlaying) activeController.pause() else activeController.play()
                                },
                                colors = androidx.compose.material3.IconButtonDefaults.filledIconButtonColors(
                                    containerColor = Color(0xFFE9C77A),
                                    contentColor = Color(0xFF171120)
                                )
                            ) {
                                Icon(if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = if (isPlaying) "Pause" else "Play",
                                    modifier = Modifier.size(28.dp))
                            }
                            IconButton(
                                enabled = nextIndex != null,
                                onClick = { nextIndex?.let { playTracks(queuedTracks, it) } }
                            ) {
                                Text("⏭", color = if (nextIndex != null) Color(0xFFE8DFF0) else Color(0xFF665B70),
                                    style = MaterialTheme.typography.titleLarge)
                            }
                        }
                    }
                },
                dismissButton = {
                    TextButton(onClick = ::closeNowPlaying) {
                        Text("Close", color = Color(0xFFB9AEC8))
                    }
                }
            )
        }
        if (lyricsFullScreenOpen) {
            activeController?.takeIf { it.currentMediaItem != null }?.let { lyricsPlayer ->
                SwarlyxImmersiveLyricsDialog(
                    trackId = currentMediaId ?: "swarlyx-current",
                    title = playingTitle ?: "Now playing",
                    artist = playingArtist ?: "YouTube Music",
                    document = lyricsDocument,
                    player = lyricsPlayer,
                    loading = lyricsLoading,
                    error = lyricsError,
                    initialOffsetMs = lyricOffsetMs,
                    romanizationEnabled = lyricsRomanizationEnabled,
                    onRomanizationChange = { lyricsRomanizationEnabled = it },
                    onOffsetChange = { offset ->
                        lyricOffsetMs = offset.coerceIn(-500L, 500L)
                        scope.launch {
                            database.dao().updateLyricsOffset(
                                currentMediaId ?: return@launch,
                                lyricOffsetMs
                            )
                        }
                    },
                    onDismiss = ::closeImmersiveLyrics
                )
            }
        }
    }
}



@Composable
private fun SwarlyxAudioPulse(isPlaying: Boolean) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.height(28.dp)
    ) {
        SwarlyxPulseBar(isPlaying, 0)
        SwarlyxPulseBar(isPlaying, 90)
        SwarlyxPulseBar(isPlaying, 180)
        SwarlyxPulseBar(isPlaying, 270)
        SwarlyxPulseBar(isPlaying, 360)
    }
}

@Composable
private fun SwarlyxPulseBar(isPlaying: Boolean, delayMs: Int) {
    val transition = rememberInfiniteTransition()
    val animatedHeight by transition.animateFloat(
        initialValue = 5f,
        targetValue = 23f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 460, delayMillis = delayMs, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        )
    )
    Box(
        Modifier.width(4.dp)
            .height((if (isPlaying) animatedHeight else 5f).dp)
            .background(Color(0xFFE9C77A), RoundedCornerShape(4.dp))
    )
}

private object AudioArtworkMemoryCache : LruCache<String, Bitmap>(12 * 1024) {
    override fun sizeOf(key: String, value: Bitmap): Int =
        (value.byteCount / 1024).coerceAtLeast(1)
}

@Composable
private fun AudioArtwork(url: String?, modifier: Modifier = Modifier) {
    val bitmap by produceState<Bitmap?>(initialValue = null, key1 = url) {
        value = url?.let(AudioArtworkMemoryCache::get)
        if (value == null && !url.isNullOrBlank() && url.startsWith("https://")) {
            val loaded = withContext(Dispatchers.IO) {
                var connection: HttpURLConnection? = null
                try {
                    connection = (URL(url).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 5_000
                        readTimeout = 7_000
                        instanceFollowRedirects = true
                        setRequestProperty("User-Agent", "VidxSrot-Peak/1.0 Android")
                        setRequestProperty("Referer", "https://www.youtube.com/")
                    }
                    if (connection.responseCode !in 200..299 ||
                        connection.contentLengthLong > 6L * 1024L * 1024L) null
                    else connection.inputStream.use { stream -> BitmapFactory.decodeStream(stream) }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    null
                } finally {
                    connection?.disconnect()
                }
            }
            if (loaded != null) {
                AudioArtworkMemoryCache.put(url, loaded)
                value = loaded
            }
        }
    }
    Surface(modifier, color = Color(0xFF28203A), shape = RoundedCornerShape(12.dp)) {
        if (bitmap != null) {
            Image(bitmap!!.asImageBitmap(), contentDescription = "Album artwork",
                modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(Icons.Default.MusicNote, contentDescription = null, tint = Color(0xFFFFE6AE))
            }
        }
    }
}

private fun formatSwarlyxTime(milliseconds: Long): String {
    val totalSeconds = (milliseconds.coerceAtLeast(0L) / 1_000L)
    return "%d:%02d".format(totalSeconds / 60L, totalSeconds % 60L)
}
