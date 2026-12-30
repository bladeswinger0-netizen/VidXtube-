package app.vidxtube.swarlyx

import android.content.ComponentName
import android.content.Context
import android.net.Uri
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
import app.vidxtube.core.database.AudioQueueEntity
import app.vidxtube.core.database.SwarlyxVaultDao
import app.vidxtube.core.model.AudioQueuePolicy
import app.vidxtube.core.model.AudioRepeatMode
import app.vidxtube.core.player.organ.PlaybackFocusManager
import app.vidxtube.swarlyx.extraction.SwarlyxAudioExtractor
import app.vidxtube.swarlyx.lyrics.LrclibLyricsRepository
import app.vidxtube.swarlyx.lyrics.SwarlyxTrackLyrics
import app.vidxtube.swarlyx.lyrics.YtMusicInnerTubeLyricsClient
import app.vidxtube.swarlyx.search.SwarlyxTrack
import app.vidxtube.swarlyx.search.YtMusicInnerTubeSearchClient
import app.vidxtube.swarlyx.search.YtMusicRadioQueueClient
import app.vidxtube.swarlyx.service.SwarlyxPlaybackService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Independent Swarlyx state owner. No VidxLY selected-video or stream state is referenced. */
@UnstableApi
class SwarlyxViewModel(
    private val appContext: Context,
    private val dao: SwarlyxVaultDao
) : ViewModel() {
    private val extractor = SwarlyxAudioExtractor()
    private val searchClient = YtMusicInnerTubeSearchClient()
    private val radioClient = YtMusicRadioQueueClient()
    private val lrclib = LrclibLyricsRepository()
    private val innerTubeLyrics = YtMusicInnerTubeLyricsClient()
    private val queueMutex = Mutex()
    private var controller: MediaController? = null
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private val _playerController = MutableStateFlow<MediaController?>(null)
    val playerController: StateFlow<MediaController?> = _playerController.asStateFlow()
    private var extractionJob: Job? = null
    private var lyricsJob: Job? = null
    private var radioJob: Job? = null
    private var shuffleOrder: List<Int> = emptyList()
    private var repeatMode: AudioRepeatMode = AudioRepeatMode.OFF
    // Tracks the destination while extraction is in flight so rapid Next/Previous
    // taps advance from the pending item instead of repeatedly selecting the old one.
    private var pendingTrackId: String? = null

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
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()
    private val _searchLoading = MutableStateFlow(false)
    val searchLoading: StateFlow<Boolean> = _searchLoading.asStateFlow()

    init {
        viewModelScope.launch(Dispatchers.IO) {
            _queuedTracks.value = dao.getAudioQueue().map(AudioQueueEntity::toTrack)
            val activeId = controller?.currentMediaItem?.mediaId
            _currentTrack.value = _queuedTracks.value.firstOrNull { it.videoId == activeId }
        }
        val token = SessionToken(appContext, ComponentName(appContext, SwarlyxPlaybackService::class.java))
        val future = MediaController.Builder(appContext, token).buildAsync()
        controllerFuture = future
        future.addListener({
            runCatching { future.get() }.onSuccess { mediaController ->
                controller = mediaController
                _playerController.value = mediaController
                PlaybackFocusManager.registerSwarlyx(mediaController)
                _isPlaying.value = mediaController.isPlaying
                _durationMs.value = mediaController.duration.takeIf { it > 0L } ?: 0L
                _currentTrack.value = _queuedTracks.value.firstOrNull {
                    it.videoId == mediaController.currentMediaItem?.mediaId
                }
                mediaController.addListener(object : Player.Listener {
                    override fun onIsPlayingChanged(isPlaying: Boolean) { _isPlaying.value = isPlaying }
                    override fun onPlaybackStateChanged(playbackState: Int) {
                        _durationMs.value = mediaController.duration.takeIf { it > 0L } ?: 0L
                        if (playbackState == Player.STATE_ENDED && mediaController.currentMediaItem != null) {
                            skipNext()
                        }
                    }
                    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                        val id = mediaItem?.mediaId ?: return
                        _currentTrack.value = _queuedTracks.value.firstOrNull { it.videoId == id }
                    }
                })
            }.onFailure { _error.value = it.localizedMessage ?: "Swarlyx audio service could not connect." }
        }, ContextCompat.getMainExecutor(appContext))
        viewModelScope.launch {
            while (true) {
                controller?.let { _positionMs.value = it.currentPosition.coerceAtLeast(0L) }
                delay(200L)
            }
        }
    }

    suspend fun searchTracksNow(query: String): List<SwarlyxTrack> = searchClient.searchTracks(query)

    fun search(query: String) {
        viewModelScope.launch {
            _searchLoading.value = true
            _error.value = null
            try { _searchResults.value = searchClient.searchTracks(query) }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (failure: Exception) { _error.value = failure.localizedMessage ?: "Song search failed." }
            finally { _searchLoading.value = false }
        }
    }

    /** A single search-result tap replaces the queue and starts playback immediately. */
    suspend fun playTrackWithRadio(seedTrack: SwarlyxTrack) {
        radioJob?.cancel()
        replaceQueue(listOf(seedTrack), 0)
        playTrackAtIndex(0)
        radioJob = viewModelScope.launch {
            val radio = radioClient.fetchRadioQueue(seedTrack.videoId, setOf(seedTrack.videoId))
            if (radio.isNotEmpty()) appendTracks(radio)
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
        val track = _queuedTracks.value.getOrNull(index) ?: return
        extractionJob?.cancel(); lyricsJob?.cancel()
        pendingTrackId = track.videoId
        _error.value = null; _currentTrack.value = track; _lyrics.value = null; _positionMs.value = 0L
        // Stop the outgoing item while the next recording's signed audio URL is resolved.
        controller?.pause()
        PlaybackFocusManager.onSwarlyxPlaybackStarting()
        lyricsJob = viewModelScope.launch {
            val primary = lrclib.getLyrics(track.title, track.artistName, track.durationMs?.div(1_000L))
            _lyrics.value = if (primary?.isSynced == true) primary else innerTubeLyrics.getLyricsByVideoId(track.videoId) ?: primary
        }
        extractionJob = viewModelScope.launch {
            val result = extractor.extractBestAudio(track.watchUrl)
            result.onSuccess { audio ->
                val item = MediaItem.Builder().setMediaId(track.videoId).setUri(Uri.parse(audio.streamUrl))
                    .apply { audio.mimeType?.let { setMimeType(it) } }
                    .setMediaMetadata(MediaMetadata.Builder().setTitle(track.title).setArtist(track.artistName)
                        .setArtworkUri(track.artworkUrl?.let { Uri.parse(it) }).build()).build()
                val active = controller ?: run {
                    pendingTrackId = null
                    _error.value = "Swarlyx audio service is not connected."
                    return@onSuccess
                }
                try {
                    PlaybackFocusManager.onSwarlyxPlaybackStarting()
                    active.setMediaItem(item, 0L)
                    active.prepare()
                    active.playWhenReady = true
                    active.play()
                    pendingTrackId = null
                    _durationMs.value = track.durationMs ?: 0L
                } catch (failure: Exception) {
                    pendingTrackId = null
                    _error.value = failure.localizedMessage?.takeIf(String::isNotBlank)
                        ?: "Swarlyx playback service could not start. Please try again."
                }
            }.onFailure { failure ->
                if (failure is CancellationException) throw failure
                pendingTrackId = null
                val history = failureHistory + track.videoId
                val attempted = _queuedTracks.value.mapIndexedNotNull { i, value -> i.takeIf { value.videoId in history } }.toSet()
                val next = AudioQueuePolicy.nextAfterFailure(_queuedTracks.value.size, index,
                    if (repeatMode == AudioRepeatMode.ONE) AudioRepeatMode.OFF else repeatMode,
                    shuffleOrder.takeIf { it.size == _queuedTracks.value.size }, attempted)
                if (next != null) playTrackAtIndex(next, history)
                else _error.value = failure.localizedMessage ?: "No playable audio stream was returned."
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

    fun skipNext() {
        val queue = _queuedTracks.value
        val currentId = pendingTrackId ?: controller?.currentMediaItem?.mediaId ?: _currentTrack.value?.videoId
        val index = queue.indexOfFirst { it.videoId == currentId }
        val next = AudioQueuePolicy.nextIndex(
            queue.size, index, repeatMode,
            shuffleOrder.takeIf { it.size == queue.size }
        )
        if (next != null) {
            playTrackAtIndex(next)
            return
        }
        val seed = _currentTrack.value ?: queue.getOrNull(index) ?: return
        if (radioJob?.isActive == true) return
        radioJob = viewModelScope.launch {
            try {
                val more = radioClient.fetchRadioQueue(
                    seed.videoId, _queuedTracks.value.map(SwarlyxTrack::videoId).toSet()
                )
                if (more.isEmpty()) {
                    _error.value = "YouTube Music did not return more radio recommendations."
                    return@launch
                }
                appendTracks(more)
                val firstAdded = _queuedTracks.value.indexOfFirst { it.videoId == more.first().videoId }
                if (firstAdded >= 0) playTrackAtIndex(firstAdded)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                _error.value = failure.localizedMessage?.takeIf(String::isNotBlank)
                    ?: "Swarlyx could not advance to the next song."
            }
        }
    }

    fun skipPrevious() {
        val active = controller ?: return
        val queue = _queuedTracks.value
        val currentId = pendingTrackId ?: active.currentMediaItem?.mediaId ?: _currentTrack.value?.videoId
        val index = queue.indexOfFirst { it.videoId == currentId }
        val previous = AudioQueuePolicy.previousIndex(queue.size, index, active.currentPosition, shuffleOrder = shuffleOrder.takeIf { it.size == queue.size }) ?: return
        if (previous == index) active.seekTo(0L) else playTrackAtIndex(previous)
    }

    fun setQueuePolicy(mode: AudioRepeatMode, order: List<Int>) {
        repeatMode = mode
        shuffleOrder = order.toList()
        controller?.repeatMode = when {
            mode == AudioRepeatMode.ONE -> Player.REPEAT_MODE_ONE
            mode == AudioRepeatMode.ALL && _queuedTracks.value.size == 1 -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    fun togglePlayback() { controller?.let { if (it.isPlaying || it.playWhenReady) it.pause() else it.play() } }
    fun seekTo(positionMs: Long) { controller?.seekTo(positionMs.coerceAtLeast(0L)) }

    private suspend fun replaceQueue(queue: List<SwarlyxTrack>, selectedIndex: Int) {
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
        }
    }
    override fun onCleared() {
        PlaybackFocusManager.registerSwarlyx(null)
        controller = null
        _playerController.value = null
        controllerFuture?.let { MediaController.releaseFuture(it) }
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
