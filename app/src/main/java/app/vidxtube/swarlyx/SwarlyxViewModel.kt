package app.vidxtube.swarlyx

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import app.vidxtube.core.database.AudioHistoryEntity
import app.vidxtube.core.database.AudioQueueEntity
import app.vidxtube.core.database.SwarlyxVaultDao
import app.vidxtube.core.model.AudioQueuePolicy
import app.vidxtube.core.model.AudioRepeatMode
import app.vidxtube.core.model.SabrPlaybackMetadata
import app.vidxtube.core.player.PlaybackCommands
import app.vidxtube.core.player.organ.PlaybackFocusManager
import app.vidxtube.core.player.organ.onControllerLooper
import app.vidxtube.swarlyx.extraction.SwarlyxAudioExtractor
import app.vidxtube.swarlyx.extraction.ExtractedSwarlyxAudio
import app.vidxtube.swarlyx.lyrics.BetterLyricsAndUnisonClient
import app.vidxtube.swarlyx.lyrics.ChaquopyLyricsClient
import app.vidxtube.swarlyx.lyrics.LrclibLyricsRepository
import app.vidxtube.swarlyx.lyrics.SwarlyxTrackLyrics
import app.vidxtube.swarlyx.lyrics.YtMusicInnerTubeLyricsClient
import app.vidxtube.swarlyx.search.SwarlyxTrack
import app.vidxtube.swarlyx.search.YtMusicInnerTubeSearchClient
import app.vidxtube.swarlyx.search.YtMusicRadioQueueClient
import app.vidxtube.swarlyx.service.SwarlyxPlaybackService
import app.vidxtube.swarlyx.service.SwarlyxStreamRecovery
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicReference

/** Independent Swarlyx state owner. No VidxLY selected-video or stream state is referenced. */
@UnstableApi
class SwarlyxViewModel(
    private val appContext: Context,
    private val dao: SwarlyxVaultDao
) : ViewModel() {
    private val extractor = SwarlyxAudioExtractor(appContext)
    private val searchClient = YtMusicInnerTubeSearchClient()
    private val radioClient = YtMusicRadioQueueClient()
    private val betterLyricsAndUnison = BetterLyricsAndUnisonClient()
    private val chaquopyLyrics = ChaquopyLyricsClient(appContext)
    private val lrclib = LrclibLyricsRepository()
    private val innerTubeLyrics = YtMusicInnerTubeLyricsClient()
    private val queueMutex = Mutex()
    private var controller: MediaController? = null
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private val _playerController = MutableStateFlow<MediaController?>(null)
    val playerController: StateFlow<MediaController?> = _playerController.asStateFlow()
    private var extractionJob: Job? = null
    private var prefetchJob: Job? = null
    private var streamRecoveryJob: Job? = null
    private val prefetchedAudio = AtomicReference<PrefetchedAudio?>(null)
    private var lyricsJob: Job? = null
    private var radioJob: Job? = null
    private var searchJob: Job? = null
    private var searchGeneration = 0L
    private var shuffleOrder: List<Int> = emptyList()
    private var repeatMode: AudioRepeatMode = AudioRepeatMode.OFF
    private var shuffleEnabled: Boolean = false
    // Tracks the destination while extraction is in flight so rapid Next/Previous
    // taps advance from the pending item instead of repeatedly selecting the old one.
    private var pendingTrackId: String? = null
    private var requestGeneration = 0L
    private var controllerListener: Player.Listener? = null
    private var controllerConnectionReleased = false
    private var lastHandledEndedMediaId: String? = null

    private val _queuedTracks = MutableStateFlow<List<SwarlyxTrack>>(emptyList())
    val queuedTracks: StateFlow<List<SwarlyxTrack>> = _queuedTracks.asStateFlow()
    private val _currentTrack = MutableStateFlow<SwarlyxTrack?>(null)
    val currentTrack: StateFlow<SwarlyxTrack?> = _currentTrack.asStateFlow()
    private val _searchResults = MutableStateFlow<List<SwarlyxTrack>>(emptyList())
    val searchResults: StateFlow<List<SwarlyxTrack>> = _searchResults.asStateFlow()
    private val _lyrics = MutableStateFlow<SwarlyxTrackLyrics?>(null)
    val lyrics: StateFlow<SwarlyxTrackLyrics?> = _lyrics.asStateFlow()
    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()
    private val _positionMs = MutableStateFlow(0L)
    val positionMs: StateFlow<Long> = _positionMs.asStateFlow()
    private val _durationMs = MutableStateFlow(0L)
    val durationMs: StateFlow<Long> = _durationMs.asStateFlow()
    private val _repeatMode = MutableStateFlow(AudioRepeatMode.OFF)
    val repeatModeState: StateFlow<AudioRepeatMode> = _repeatMode.asStateFlow()
    private val _shuffleEnabled = MutableStateFlow(false)
    val shuffleEnabledState: StateFlow<Boolean> = _shuffleEnabled.asStateFlow()
    private val _currentMediaId = MutableStateFlow<String?>(null)
    val currentMediaId: StateFlow<String?> = _currentMediaId.asStateFlow()
    private val _currentTitle = MutableStateFlow<String?>(null)
    val currentTitle: StateFlow<String?> = _currentTitle.asStateFlow()
    private val _currentArtist = MutableStateFlow<String?>(null)
    val currentArtist: StateFlow<String?> = _currentArtist.asStateFlow()
    private val _currentArtworkUrl = MutableStateFlow<String?>(null)
    val currentArtworkUrl: StateFlow<String?> = _currentArtworkUrl.asStateFlow()
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()
    private val _searchLoading = MutableStateFlow(false)
    val searchLoading: StateFlow<Boolean> = _searchLoading.asStateFlow()

    init {
        viewModelScope.launch(Dispatchers.IO) {
            // Database work stays on IO. MediaController state is read only after its
            // connection callback runs on the application/main looper.
            _queuedTracks.value = dao.getAudioQueue().map(AudioQueueEntity::toTrack)
        }
        val token = SessionToken(appContext, ComponentName(appContext, SwarlyxPlaybackService::class.java))
        val future = MediaController.Builder(appContext, token).buildAsync()
        controllerFuture = future
        future.addListener({
            if (controllerConnectionReleased) return@addListener
            val mediaController = try {
                future.get()
            } catch (failure: Throwable) {
                if (!controllerConnectionReleased) {
                    _error.value = failure.localizedMessage ?: "Swarlyx audio service could not connect."
                }
                return@addListener
            }
            if (controllerConnectionReleased) return@addListener

            controller = mediaController
            _playerController.value = mediaController
            PlaybackFocusManager.registerSwarlyx(mediaController)
            mediaController.onControllerLooper { active ->
                _isPlaying.value = active.isPlaying
                _durationMs.value = active.duration.takeIf { it > 0L } ?: 0L
                active.currentMediaItem?.let { item ->
                    _currentMediaId.value = item.mediaId
                    _currentTitle.value = item.mediaMetadata.title?.toString()
                    _currentArtist.value = item.mediaMetadata.artist?.toString()
                    _currentArtworkUrl.value = item.mediaMetadata.artworkUri?.toString()
                    _currentTrack.value = _queuedTracks.value.firstOrNull { it.videoId == item.mediaId }
                }
            }
            val listener = object : Player.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    if (controller !== mediaController || controllerConnectionReleased) return
                    _isPlaying.value = isPlaying
                }
                override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                    if (controller !== mediaController || controllerConnectionReleased) return
                    _isPlaying.value = false
                    val statusCode = SwarlyxStreamRecovery.responseCode(error.cause)
                    val failedTrack = _currentTrack.value
                    if ((statusCode == 403 || statusCode == 410) && failedTrack != null) {
                        streamRecoveryJob?.cancel()
                        val positionSnapshot = mediaController.currentPosition.coerceAtLeast(0L)
                        val resumePlayback = mediaController.playWhenReady
                        val mediaId = failedTrack.videoId
                        val generation = requestGeneration
                        _error.value = "Refreshing the expired Swarlyx stream…"
                        streamRecoveryJob = viewModelScope.launch {
                            val recovered = SwarlyxStreamRecovery.refresh(statusCode, {
                                extractor.extractBestAudio(mediaId, failedTrack.artistName).getOrThrow()
                                    .also { audio ->
                                        if (!audio.streamUrl.startsWith("https://") &&
                                            !audio.streamUrl.startsWith("http://")
                                        ) {
                                            audio.sabrMetadata?.clearProofToken()
                                            error("A fresh direct audio URL was not available.")
                                        }
                                    }
                            }, { audio ->
                                val freshItem = MediaItem.Builder()
                                    .setMediaId(mediaId)
                                    .setUri(Uri.parse(audio.streamUrl))
                                    .apply { audio.mimeType?.let { setMimeType(it) } }
                                    .setMediaMetadata(
                                        MediaMetadata.Builder()
                                            .setTitle(failedTrack.title)
                                            .setArtist(failedTrack.artistName)
                                            .setArtworkUri(failedTrack.artworkUrl?.let(Uri::parse))
                                            .build()
                                    )
                                    .build()
                                audio.sabrMetadata?.clearProofToken()
                                mediaController.onControllerLooper { connected ->
                                    if (controller !== mediaController || controllerConnectionReleased ||
                                        generation != requestGeneration ||
                                        connected.currentMediaItem?.mediaId != mediaId
                                    ) return@onControllerLooper
                                    connected.setMediaItem(freshItem, positionSnapshot)
                                    connected.prepare()
                                    connected.playWhenReady = resumePlayback
                                    if (resumePlayback) connected.play()
                                }
                            })
                            // A recovery belongs only to the item/controller generation
                            // that failed. Never let a late result clear or replace a newer
                            // track's error state.
                            if (generation != requestGeneration ||
                                controller !== mediaController ||
                                controllerConnectionReleased ||
                                _currentMediaId.value != mediaId
                            ) return@launch
                            _error.value = if (recovered) null
                                else "The Swarlyx stream expired and could not be refreshed."
                        }
                    } else {
                        _error.value = error.localizedMessage?.takeIf(String::isNotBlank)
                            ?: "Swarlyx audio playback failed."
                    }
                }
                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (controller !== mediaController || controllerConnectionReleased) return
                    _durationMs.value = mediaController.duration.takeIf { it > 0L } ?: 0L
                    val endedId = mediaController.currentMediaItem?.mediaId
                    if (playbackState == Player.STATE_ENDED && endedId != null &&
                        endedId != lastHandledEndedMediaId &&
                        pendingTrackId == null &&
                        extractionJob?.isActive != true
                    ) {
                        lastHandledEndedMediaId = endedId
                        skipNext()
                    }
                }
                override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                    if (controller !== mediaController || controllerConnectionReleased) return
                    val id = mediaItem?.mediaId ?: return
                    lastHandledEndedMediaId = null
                    _currentMediaId.value = id
                    _queuedTracks.value.firstOrNull { it.videoId == id }?.let { matched ->
                        _currentTrack.value = matched
                        _currentTitle.value = matched.title
                        _currentArtist.value = matched.artistName
                        _currentArtworkUrl.value = matched.artworkUrl
                    }
                    if (id.matches(Regex("[A-Za-z0-9_-]{11}"))) {
                        // Snapshot every MediaController value while inside its listener
                        // callback (application looper). Never dereference the controller
                        // from the IO coroutine used for Room writes.
                        val metadata = mediaItem.mediaMetadata
                        val durationSnapshot = mediaController.duration.takeIf { it > 0L }
                        val title = metadata.title?.toString()?.takeIf(String::isNotBlank)
                        if (title != null) {
                            viewModelScope.launch(Dispatchers.IO) {
                                try {
                                    dao.recordAudioHistory(
                                        AudioHistoryEntity(
                                            videoId = id,
                                            title = title,
                                            artistName = metadata.artist?.toString()?.takeIf(String::isNotBlank),
                                            artworkUrl = metadata.artworkUri?.toString(),
                                            durationMs = durationSnapshot,
                                            watchUrl = "https://www.youtube.com/watch?v=$id",
                                            playedAt = System.currentTimeMillis()
                                        )
                                    )
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (failure: Exception) {
                                    _error.value = failure.localizedMessage?.takeIf(String::isNotBlank)
                                        ?: "Playback history could not be saved."
                                }
                            }
                        }
                    }
                }
            }
            controllerListener = listener
            mediaController.onControllerLooper { active ->
                try {
                    active.addListener(listener)
                } catch (failure: Throwable) {
                    controller = null
                    _playerController.value = null
                    PlaybackFocusManager.registerSwarlyx(null)
                    runCatching { active.release() }
                    _error.value = failure.localizedMessage ?: "Swarlyx player listener could not attach."
                }
            }
        }, ContextCompat.getMainExecutor(appContext))
        viewModelScope.launch {
            while (true) {
                controller.onControllerLooper { active ->
                    _positionMs.value = active.currentPosition.coerceAtLeast(0L)
                    _durationMs.value = active.duration.takeIf { it > 0L } ?: 0L
                    _isPlaying.value = active.isPlaying
                }
                delay(200L)
            }
        }
    }

    suspend fun searchTracksNow(query: String): List<SwarlyxTrack> = searchClient.searchTracks(query)

    fun search(query: String) {
        val normalized = query.trim()
        val generation = ++searchGeneration
        searchJob?.cancel()
        if (normalized.isBlank()) {
            _searchResults.value = emptyList()
            _searchLoading.value = false
            return
        }
        searchJob = viewModelScope.launch {
            _searchLoading.value = true
            _error.value = null
            try {
                val results = searchClient.searchTracks(normalized)
                currentCoroutineContext().ensureActive()
                if (generation == searchGeneration) {
                    _searchResults.value = results.distinctBy(SwarlyxTrack::videoId)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                if (generation == searchGeneration) {
                    _error.value = failure.localizedMessage?.takeIf(String::isNotBlank)
                        ?: "Song search failed."
                }
            } finally {
                if (generation == searchGeneration) _searchLoading.value = false
            }
        }
    }

    /** A single search-result tap replaces the queue and starts playback immediately. */
    suspend fun playTrackWithRadio(seedTrack: SwarlyxTrack) {
        radioJob?.cancel()
        replaceQueue(listOf(seedTrack), 0)
        playTrackAtIndex(0)
        radioJob = viewModelScope.launch {
            try {
                val radio = radioClient.fetchRadioQueue(seedTrack.videoId, setOf(seedTrack.videoId))
                currentCoroutineContext().ensureActive()
                if (radio.isNotEmpty() && _currentTrack.value?.videoId == seedTrack.videoId) {
                    appendTracks(radio)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                // Radio is supplementary: a provider/network failure must never
                // terminate the process or interrupt the selected song.
                _error.value = failure.localizedMessage?.takeIf(String::isNotBlank)
                    ?: "Radio recommendations are temporarily unavailable."
            }
        }
    }

    suspend fun playNewQueue(source: List<SwarlyxTrack>, selectedIndex: Int) {
        radioJob?.cancel()
        val target = source.getOrNull(selectedIndex) ?: return
        val queue = source.distinctBy(SwarlyxTrack::videoId)
        val index = queue.indexOfFirst { it.videoId == target.videoId }
        if (index < 0) return
        replaceQueue(queue, index)
        playTrackAtIndex(index)
    }

    suspend fun reloadQueue() {
        queueMutex.withLock {
            val updated = dao.getAudioQueue().map(AudioQueueEntity::toTrack)
            _queuedTracks.value = updated
            val currentId = _currentTrack.value?.videoId
            if (currentId != null && updated.none { it.videoId == currentId }) _currentTrack.value = null
        }
    }

    fun playTrackAtIndex(index: Int, failureHistory: Set<String> = emptySet()) {
        val initialQueue = _queuedTracks.value
        val initialTrack = initialQueue.getOrNull(index) ?: return
        val generation = ++requestGeneration
        extractionJob?.cancel()
        lyricsJob?.cancel()
        // A refresh for the previous item must not race this new selection.
        streamRecoveryJob?.cancel()
        streamRecoveryJob = null
        pendingTrackId = initialTrack.videoId
        _error.value = null
        _currentTrack.value = initialTrack
        _currentMediaId.value = initialTrack.videoId
        _currentTitle.value = initialTrack.title
        _currentArtist.value = initialTrack.artistName
        _currentArtworkUrl.value = initialTrack.artworkUrl
        _lyrics.value = null
        _positionMs.value = 0L

        // Keep the currently playing item audible while the next source resolves.
        // The new MediaItem replaces it atomically only after extraction succeeds.
        PlaybackFocusManager.onSwarlyxPlaybackStarting()

        lyricsJob = viewModelScope.launch {
            val durationSeconds = initialTrack.durationMs
                ?.takeIf { it > 0L }
                ?.div(1_000L)

            suspend fun attempt(
                provider: suspend () -> SwarlyxTrackLyrics?
            ): SwarlyxTrackLyrics? =
                try {
                    provider()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Throwable) {
                    null
                }

            val providers: List<suspend () -> SwarlyxTrackLyrics?> = listOf(
                {
                    betterLyricsAndUnison.getBetterLyrics(
                        initialTrack.videoId,
                        initialTrack.title,
                        initialTrack.artistName,
                        durationSeconds,
                        initialTrack.albumName
                    )
                },
                {
                    betterLyricsAndUnison.getUnisonLyrics(initialTrack.videoId)
                },
                {
                    chaquopyLyrics.getLyrics(
                        initialTrack.title,
                        initialTrack.artistName,
                        durationSeconds
                    )
                },
                {
                    // Native LRCLIB remains an independent safety net if the Python
                    // runtime or one of its bundled providers is unavailable.
                    lrclib.getLyrics(
                        initialTrack.title,
                        initialTrack.artistName,
                        durationSeconds
                    )
                },
                {
                    innerTubeLyrics.getLyricsByVideoId(initialTrack.videoId)
                }
            )

            // Query every independent catalogue before choosing. A line-synced result
            // must not win merely because its provider responded first: word-level
            // cues are the defining input for the karaoke renderer.
            val results = supervisorScope {
                providers.map { provider ->
                    async(Dispatchers.IO) { attempt(provider) }
                }.awaitAll()
            }
            currentCoroutineContext().ensureActive()
            if (generation != requestGeneration) return@launch

            fun quality(result: SwarlyxTrackLyrics): Long {
                val timedLines = result.syncedLines
                val wordLines = timedLines.count { it.words.isNotEmpty() }
                val wordCount = timedLines.sumOf { it.words.size }
                // Word-timed coverage dominates line count. A longer plain LRC
                // must never outrank a shorter genuine karaoke result.
                return when {
                    !result.isSynced || timedLines.isEmpty() -> 0L
                    wordCount > 0 -> 1_000_000L + wordLines * 10_000L + wordCount * 100L + timedLines.size
                    else -> 100_000L + timedLines.size
                }
            }

            val bestSynced = results.filterNotNull()
                .filter { it.isSynced && it.syncedLines.isNotEmpty() }
                .maxByOrNull(::quality)
            val plainFallback = results.filterNotNull()
                .firstOrNull { !it.plainLyrics.isNullOrBlank() && quality(it) == 0L }

            currentCoroutineContext().ensureActive()
            if (generation == requestGeneration) {
                _lyrics.value = bestSynced ?: plainFallback
            }
        }

        extractionJob = viewModelScope.launch(Dispatchers.Main.immediate) {
            val attemptedIds = failureHistory.toMutableSet()
            var candidateIndex = index
            while (generation == requestGeneration) {
                val queue = _queuedTracks.value
                val track = queue.getOrNull(candidateIndex) ?: run {
                    pendingTrackId = null
                    _error.value = "No playable audio stream was returned."
                    return@launch
                }
                pendingTrackId = track.videoId
                _currentTrack.value = track
                var unclaimedSabrMetadata: SabrPlaybackMetadata? = null
                try {
                    val audio = takePrefetchedAudio(track.videoId)
                        ?: extractor.extractBestAudio(track.watchUrl, track.artistName).getOrThrow()
                    unclaimedSabrMetadata = audio.sabrMetadata
                    currentCoroutineContext().ensureActive()
                    if (generation != requestGeneration) {
                        unclaimedSabrMetadata?.clearProofToken()
                        unclaimedSabrMetadata = null
                        return@launch
                    }

                    val active = controller
                    if (active == null) {
                        unclaimedSabrMetadata?.clearProofToken()
                        unclaimedSabrMetadata = null
                        pendingTrackId = null
                        _error.value = "Swarlyx audio service is not connected."
                        return@launch
                    }
                    if (audio.sabrMetadata != null) {
                        PlaybackFocusManager.onSwarlyxPlaybackStarting()
                        PlaybackCommands.playSwarlyxSabr(
                            context = appContext,
                            uri = audio.streamUrl,
                            title = track.title,
                            mediaId = track.videoId,
                            artist = track.artistName,
                            artworkUri = track.artworkUrl,
                            sabrMetadata = audio.sabrMetadata
                        )
                        // Ownership has moved into the bounded service handoff registry.
                        unclaimedSabrMetadata = null
                        pendingTrackId = null
                        _durationMs.value = track.durationMs ?: audio.durationSeconds * 1_000L
                        scheduleNextPrefetch(track.videoId)
                        return@launch
                    }
                    val item = MediaItem.Builder()
                        .setMediaId(track.videoId)
                        .setUri(Uri.parse(audio.streamUrl))
                        .apply { audio.mimeType?.let { setMimeType(it) } }
                        .setMediaMetadata(
                            MediaMetadata.Builder()
                                .setTitle(track.title)
                                .setArtist(track.artistName)
                                .setArtworkUri(track.artworkUrl?.let { Uri.parse(it) })
                                .build()
                        )
                        .build()

                    active.onControllerLooper { connected ->
                        if (generation != requestGeneration) return@onControllerLooper
                        PlaybackFocusManager.onSwarlyxPlaybackStarting()
                        connected.setMediaItem(item, 0L)
                        connected.prepare()
                        connected.playWhenReady = true
                        connected.play()
                        pendingTrackId = null
                        _durationMs.value = track.durationMs ?: 0L
                    }
                    scheduleNextPrefetch(track.videoId)
                    return@launch
                } catch (cancelled: CancellationException) {
                    unclaimedSabrMetadata?.clearProofToken()
                    throw cancelled
                } catch (failure: Throwable) {
                    unclaimedSabrMetadata?.clearProofToken()
                    currentCoroutineContext().ensureActive()
                    if (generation != requestGeneration) return@launch
                    attemptedIds.add(track.videoId)
                    val currentQueue = _queuedTracks.value
                    if (attemptedIds.size >= currentQueue.size) {
                        pendingTrackId = null
                        _error.value = failure.localizedMessage?.takeIf(String::isNotBlank)
                            ?: "No playable audio stream was returned."
                        return@launch
                    }
                    val attemptedIndices = currentQueue.mapIndexedNotNull { i, value ->
                        i.takeIf { value.videoId in attemptedIds }
                    }.toSet()
                    val next = AudioQueuePolicy.nextAfterFailure(
                        currentQueue.size,
                        candidateIndex,
                        if (repeatMode == AudioRepeatMode.ONE) AudioRepeatMode.OFF else repeatMode,
                        shuffleOrder.takeIf { it.size == currentQueue.size },
                        attemptedIndices
                    )
                    if (next == null || next == candidateIndex) {
                        pendingTrackId = null
                        _error.value = failure.localizedMessage?.takeIf(String::isNotBlank)
                            ?: "No playable audio stream was returned."
                        return@launch
                    }
                    candidateIndex = next
                }
            }
        }
    }

    /**
     * Keeps at most one short-lived, ordinary audio URL in memory. SABR handoffs
     * carry ephemeral proof material and are deliberately never cached.
     */
    private data class PrefetchedAudio(
        val videoId: String,
        val audio: ExtractedSwarlyxAudio,
        val createdAtMs: Long
    )

    private fun takePrefetchedAudio(videoId: String): ExtractedSwarlyxAudio? {
        val cached = prefetchedAudio.getAndSet(null) ?: return null
        if (cached.videoId != videoId) {
            prefetchedAudio.compareAndSet(null, cached)
            return null
        }
        if (System.currentTimeMillis() - cached.createdAtMs > 60_000L) return null
        return cached.audio
    }

    private fun scheduleNextPrefetch(currentVideoId: String) {
        val queue = _queuedTracks.value
        val currentIndex = queue.indexOfFirst { it.videoId == currentVideoId }
        if (currentIndex < 0 || queue.size < 2) return
        val nextIndex = AudioQueuePolicy.nextIndex(
            queue.size,
            currentIndex,
            if (repeatMode == AudioRepeatMode.ONE) AudioRepeatMode.OFF else repeatMode,
            shuffleOrder.takeIf { it.size == queue.size }
        ) ?: return
        val next = queue.getOrNull(nextIndex) ?: return
        if (prefetchedAudio.get()?.videoId == next.videoId) return
        prefetchJob?.cancel()
        prefetchJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                val result = extractor.extractBestAudio(next.watchUrl, next.artistName).getOrThrow()
                currentCoroutineContext().ensureActive()
                // SABR metadata contains a short-lived proof token. Never retain it
                // in the prefetch cache; the normal playback path will resolve it.
                if (result.sabrMetadata != null) {
                    result.sabrMetadata.clearProofToken()
                    return@launch
                }
                prefetchedAudio.set(PrefetchedAudio(next.videoId, result, System.currentTimeMillis()))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Throwable) {
                // Prefetch is opportunistic. Playback still performs normal extraction.
            }
        }
    }

    suspend fun startRadio(seedTrack: SwarlyxTrack): Int {
        radioJob?.cancel()
        val queueAtRequest = _queuedTracks.value
        val existing = queueAtRequest.map(SwarlyxTrack::videoId).toSet()
        val recommendations = radioClient.fetchRadioQueue(seedTrack.videoId, existing + seedTrack.videoId)
        if (recommendations.isNotEmpty() && _currentTrack.value?.videoId == seedTrack.videoId) {
            appendTracks(recommendations)
            return recommendations.size
        }
        return 0
    }

    /**
     * Queue navigation is always evaluated on the main dispatcher, which is the
     * MediaController application looper. Do not execute queue transitions from
     * a controller callback: a rapid transition can otherwise re-enter extraction
     * while the previous media item is still being replaced.
     */
    fun skipNext() {
        viewModelScope.launch(Dispatchers.Main.immediate) {
            try {
                val active = controller
                val currentId = pendingTrackId
                    ?: active?.currentMediaItem?.mediaId
                    ?: _currentMediaId.value
                    ?: _currentTrack.value?.videoId
                advanceQueueFromId(currentId)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                pendingTrackId = null
                _error.value = failure.localizedMessage?.takeIf(String::isNotBlank)
                    ?: "Swarlyx could not move to the next song."
            }
        }
    }

    private fun advanceQueueFromId(currentId: String?) {
        val queue = _queuedTracks.value
        val index = queue.indexOfFirst { it.videoId == currentId }
        val next = AudioQueuePolicy.nextIndex(
            queue.size,
            index,
            repeatMode,
            shuffleOrder.takeIf { it.size == queue.size }
        )
        if (next != null) {
            playTrackAtIndex(next)
            return
        }

        val seed = _currentTrack.value ?: queue.getOrNull(index) ?: return
        if (radioJob?.isActive == true) return
        radioJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                val more = radioClient.fetchRadioQueue(
                    seed.videoId,
                    _queuedTracks.value.map(SwarlyxTrack::videoId).toSet()
                )
                currentCoroutineContext().ensureActive()
                if (more.isEmpty()) {
                    _error.value = "YouTube Music did not return more radio recommendations."
                    return@launch
                }
                appendTracks(more)
                val firstAdded = _queuedTracks.value.indexOfFirst { it.videoId == more.first().videoId }
                if (firstAdded >= 0) {
                    currentCoroutineContext().ensureActive()
                    playTrackAtIndex(firstAdded)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                _error.value = failure.localizedMessage?.takeIf(String::isNotBlank)
                    ?: "Swarlyx could not advance to the next song."
            }
        }
    }

    fun skipPrevious() {
        viewModelScope.launch(Dispatchers.Main.immediate) {
            try {
                val active = controller
                val currentId = pendingTrackId
                    ?: active?.currentMediaItem?.mediaId
                    ?: _currentMediaId.value
                    ?: _currentTrack.value?.videoId
                val queue = _queuedTracks.value
                val index = queue.indexOfFirst { it.videoId == currentId }
                val posMs = active?.currentPosition?.coerceAtLeast(0L) ?: _positionMs.value
                val previous = AudioQueuePolicy.previousIndex(
                    queueSize = queue.size,
                    currentIndex = index,
                    currentPositionMs = posMs,
                    shuffleOrder = shuffleOrder.takeIf { it.size == queue.size }
                )
                if (previous == index) {
                    active?.seekTo(0L)
                    _positionMs.value = 0L
                } else if (previous != null) {
                    playTrackAtIndex(previous)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                _error.value = failure.localizedMessage?.takeIf(String::isNotBlank)
                    ?: "Swarlyx could not move to the previous song."
            }
        }
    }

    fun setQueuePolicy(mode: AudioRepeatMode, order: List<Int>) {
        repeatMode = mode
        shuffleOrder = order.toList()
        shuffleEnabled = order.isNotEmpty()
        _repeatMode.value = mode
        _shuffleEnabled.value = shuffleEnabled
        controller.onControllerLooper { active ->
            active.repeatMode = when {
                mode == AudioRepeatMode.ONE -> Player.REPEAT_MODE_ONE
                mode == AudioRepeatMode.ALL && _queuedTracks.value.size == 1 -> Player.REPEAT_MODE_ONE
                else -> Player.REPEAT_MODE_OFF
            }
            active.shuffleModeEnabled = shuffleEnabled
        }
    }

    fun togglePlayback() {
        controller.onControllerLooper { active ->
            if (active.isPlaying) {
                active.pause()
            } else {
                PlaybackFocusManager.onSwarlyxPlaybackStarting()
                active.play()
            }
        }
    }

    fun seekTo(positionMs: Long) {
        val clamped = positionMs.coerceAtLeast(0L)
        _positionMs.value = clamped
        controller.onControllerLooper { active ->
            active.seekTo(clamped)
        }
    }

    private suspend fun replaceQueue(queue: List<SwarlyxTrack>, selectedIndex: Int) {
        prefetchJob?.cancel()
        prefetchedAudio.set(null)
        queueMutex.withLock {
            dao.replaceAudioQueue(queue.mapIndexed { order, item -> item.toEntity(order) })
            _queuedTracks.value = queue
            shuffleOrder = if (queue.isEmpty()) emptyList() else listOf(selectedIndex) + queue.indices.filter { it != selectedIndex }
        }
    }
    private suspend fun appendTracks(additions: List<SwarlyxTrack>) {
        queueMutex.withLock {
            val current = _queuedTracks.value
            val seen = current.map(SwarlyxTrack::videoId).toHashSet()
            val updated = current + additions.filter { seen.add(it.videoId) }
            if (updated.size == current.size) return
            dao.replaceAudioQueue(updated.mapIndexed { order, item -> item.toEntity(order) })
            _queuedTracks.value = updated
            _currentMediaId.value?.let(::scheduleNextPrefetch)
        }
    }
    override fun onCleared() {
        controllerConnectionReleased = true
        requestGeneration++
        extractionJob?.cancel()
        lyricsJob?.cancel()
        radioJob?.cancel()
        searchJob?.cancel()
        searchGeneration++
        prefetchJob?.cancel()
        streamRecoveryJob?.cancel()
        prefetchedAudio.set(null)

        val active = controller
        val listener = controllerListener
        if (active != null) {
            val releaseAction = Runnable {
                if (listener != null) runCatching { active.removeListener(listener) }
                runCatching { active.release() }
            }
            if (Looper.myLooper() == active.applicationLooper) {
                releaseAction.run()
            } else {
                Handler(active.applicationLooper).post(releaseAction)
            }
            PlaybackFocusManager.registerSwarlyx(null)
        } else {
            PlaybackFocusManager.registerSwarlyx(null)
            controllerFuture?.let { future -> runCatching { MediaController.releaseFuture(future) } }
        }
        controllerListener = null
        controller = null
        _playerController.value = null
        controllerFuture = null
        super.onCleared()
    }

    class Factory(private val context: Context, private val dao: SwarlyxVaultDao) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            require(modelClass.isAssignableFrom(SwarlyxViewModel::class.java))
            return SwarlyxViewModel(context.applicationContext, dao) as T
        }
    }
}

private fun AudioQueueEntity.toTrack() = SwarlyxTrack(videoId, title, artistName ?: "Unknown Artist", artistId, artworkUrl, durationMs, watchUrl)
private fun SwarlyxTrack.toEntity(order: Int) = AudioQueueEntity(videoId, title, artistName, artistId, artworkUrl, durationMs, watchUrl, order)
