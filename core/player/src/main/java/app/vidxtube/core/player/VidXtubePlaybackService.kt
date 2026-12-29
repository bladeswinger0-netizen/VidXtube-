package app.vidxtube.core.player

import android.app.PendingIntent
import android.content.Intent
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.animation.ValueAnimator
import android.net.Uri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cronet.CronetDataSource
import org.chromium.net.CronetEngine
import java.io.File
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import app.vidxtube.core.model.AudioEnginePreset
import app.vidxtube.core.model.AudioEqualizerBands
import app.vidxtube.core.network.HttpRequestHeaderPolicy
import app.vidxtube.core.extractor.NewPipeProvider
import app.vidxtube.core.extractor.VideoExtractionRepository
import app.vidxtube.core.extractor.YtDlpFallbackProvider
import app.vidxtube.core.model.ResolveOutcome
import app.vidxtube.core.model.StreamVariantSelector
import app.vidxtube.core.model.AudioStreamSelector
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One long-lived player/session owner. UI surfaces only attach a MediaController. */
@UnstableApi
class VidXtubePlaybackService : MediaSessionService() {
    private var player: ExoPlayer? = null
    private val pcmSpectrumTap = PcmSpectrumTap()
    private var handoffVolumeAnimator: ValueAnimator? = null
    private var preHandoffVolume: Float = 1f
    private var playbackCache: SimpleCache? = null
    private var cronetEngine: CronetEngine? = null
    private val cronetExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    private var session: MediaSession? = null
    private val recoveryScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var recoveryJob: Job? = null
    private var recoveryGeneration = 0L
    private val extractionRepository by lazy {
        VideoExtractionRepository(NewPipeProvider(), YtDlpFallbackProvider(applicationContext))
    }
    private var audioEffects: AudioEngineEffects? = null
    private var audioEffectsSessionId: Int = 0
    private var audioOnlyActive: Boolean = false
    private var audioEnginePreset: AudioEnginePreset = AudioEnginePreset.FLAT
    private var customEqGains: List<Int>? = null
    private var preampMillibels: Int = 0
    private val audioEnginePrefs by lazy { getSharedPreferences("dhwyani_audio_engine", MODE_PRIVATE) }
    private val mainHandler = Handler(Looper.getMainLooper())
    private var sponsorSegments: List<Pair<Long, Long>> = emptyList()
    private val skippedSegments = mutableSetOf<Int>()
    private val checkpointPrefs by lazy { getSharedPreferences("vidxsrot_playback_checkpoint", MODE_PRIVATE) }
    private val checkpointTicker = object : Runnable {
        override fun run() {
            val active = player
            if (active?.currentMediaItem != null) {
                persistCheckpointPosition()
                mainHandler.postDelayed(this, 2_000L)
            }
        }
    }
    private val sponsorTicker = object : Runnable {
        override fun run() {
            val active = player
            if (active != null && active.isPlaying && sponsorSegments.isNotEmpty()) {
                val position = active.currentPosition
                SponsorSkipPolicy.rearmIndices(position, sponsorSegments, skippedSegments).forEach(skippedSegments::remove)
                // The same policy covers normal playback and a user seek into a range.
                // Select at most one target per tick to avoid stale-position seek chains.
                SponsorSkipPolicy.nextSkipTarget(position, sponsorSegments, skippedSegments)?.let { (index, endMs) ->
                    skippedSegments.add(index)
                    active.seekTo(endMs)
                }
            }
            if (player?.isPlaying == true) mainHandler.postDelayed(this, 400L)
        }
    }

    override fun onCreate() {
        super.onCreate()
        migrateLegacyStreamCheckpoint()
        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioOutputPlaybackParams: Boolean
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioOutputPlaybackParameters(enableAudioOutputPlaybackParams)
                    .setAudioProcessors(arrayOf(pcmSpectrumTap))
                    .build()
            }
        }.setEnableDecoderFallback(true)
        val exo = ExoPlayer.Builder(this, renderersFactory)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .setMediaSourceFactory(DefaultMediaSourceFactory(cacheFactory(httpFactory())))
            .build().apply {
                setAudioAttributes(
                    AudioAttributes.Builder().setUsage(C.USAGE_MEDIA)
                        .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), true
                )
                setHandleAudioBecomingNoisy(true)
            }
        player = exo
        audioEnginePreset = AudioEnginePreset.fromId(audioEnginePrefs.getString("preset", AudioEnginePreset.FLAT.name))
        customEqGains = parseCustomEq(audioEnginePrefs.getString(PlaybackCommands.EXTRA_CUSTOM_EQ, null))
        preampMillibels = audioEnginePrefs.getInt(PlaybackCommands.EXTRA_AUDIO_PREAMP, 0).coerceIn(-1_200, 0)
        exo.addListener(object : androidx.media3.common.Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                syncAudioEffects(audioSessionId)
            }

            override fun onPlayWhenReadyChanged(
                playWhenReady: Boolean,
                reason: Int
            ) {
                // Persist the user's intent even while buffering or before the first
                // frame. isPlaying alone cannot represent a requested pause in those states.
                persistCheckpointPosition()
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                mainHandler.removeCallbacks(sponsorTicker)
                if (isPlaying) mainHandler.post(sponsorTicker)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                when (playbackState) {
                    androidx.media3.common.Player.STATE_BUFFERING -> PlaybackDiagnostics.record(PlaybackDiagnosticEvent.BUFFERING)
                    androidx.media3.common.Player.STATE_READY -> PlaybackDiagnostics.record(PlaybackDiagnosticEvent.READY)
                    androidx.media3.common.Player.STATE_ENDED -> PlaybackDiagnostics.record(PlaybackDiagnosticEvent.ENDED)
                }
                if (playbackState == androidx.media3.common.Player.STATE_ENDED) {
                    // Never resurrect a completed item after the service process
                    // is reclaimed. Autoplay may immediately install the next item.
                    mainHandler.removeCallbacks(checkpointTicker)
                    checkpointPrefs.edit().clear().apply()
                }
            }

            override fun onMediaItemTransition(
                mediaItem: MediaItem?,
                reason: Int
            ) {
                if (mediaItem != null) {
                    PlaybackDiagnostics.record(PlaybackDiagnosticEvent.MEDIA_TRANSITION)
                    skippedSegments.clear()
                    persistCheckpointPosition()
                }
            }

            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                PlaybackDiagnostics.record(PlaybackDiagnosticEvent.PLAYER_ERROR)
                if (StreamErrorClassifier.isRecoverable(error)) recoverCurrentPlayback()
            }
        })
        val activityIntent = Intent().setClassName(this, "app.vidxtube.MainActivity")
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val sessionActivity = PendingIntent.getActivity(
            this,
            0,
            activityIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        session = MediaSession.Builder(this, exo)
            .setSessionActivity(sessionActivity)
            .build()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        // A sticky restart has no fresh extraction result. Never replay a persisted
        // expiring stream URL: the Activity restores the canonical media ID and
        // asks the extractor for a fresh in-memory stream recipe.
        val commandIntent = intent ?: return START_NOT_STICKY
        if (commandIntent.action == PlaybackCommands.ACTION_ORGAN_HANDOFF_PAUSE) {
            player?.let { active ->
                handoffVolumeAnimator?.cancel()
                preHandoffVolume = active.volume.coerceIn(0f, 1f)
                if (!active.isPlaying || preHandoffVolume <= 0f) {
                    active.pause()
                } else {
                    handoffVolumeAnimator = ValueAnimator.ofFloat(preHandoffVolume, 0f).apply {
                        duration = 250L
                        addUpdateListener { animation ->
                            if (player === active) active.volume = (animation.animatedValue as Float).coerceIn(0f, 1f)
                        }
                        addListener(object : android.animation.AnimatorListenerAdapter() {
                            override fun onAnimationEnd(animation: android.animation.Animator) {
                                if (player === active) active.pause()
                                handoffVolumeAnimator = null
                            }
                            override fun onAnimationCancel(animation: android.animation.Animator) {
                                handoffVolumeAnimator = null
                            }
                        })
                        start()
                    }
                }
            }
            return START_NOT_STICKY
        }
        if (commandIntent.action == PlaybackCommands.ACTION_ORGAN_HANDOFF_RESUME) {
            handoffVolumeAnimator?.cancel()
            handoffVolumeAnimator = null
            player?.let { active ->
                if (active.currentMediaItem != null) {
                    active.volume = preHandoffVolume.coerceIn(0f, 1f)
                    active.play()
                }
            }
            return START_NOT_STICKY
        }
        if (commandIntent.action == PlaybackCommands.ACTION_CLEAR_AUDIO_SUCCESSOR ||
            commandIntent.action == PlaybackCommands.ACTION_SET_AUDIO_SUCCESSOR) {
            val activePlayer = player ?: return START_NOT_STICKY
            if (!audioOnlyActive || activePlayer.currentMediaItem == null) return START_NOT_STICKY
            val insertIndex = AudioSuccessorPolicy.insertIndex(
                activePlayer.currentMediaItemIndex, activePlayer.mediaItemCount
            ) ?: return START_NOT_STICKY
            if (insertIndex < activePlayer.mediaItemCount) {
                activePlayer.removeMediaItems(insertIndex, activePlayer.mediaItemCount)
            }
            if (commandIntent.action == PlaybackCommands.ACTION_SET_AUDIO_SUCCESSOR) {
                val mediaId = commandIntent.getStringExtra(PlaybackCommands.EXTRA_MEDIA_ID)
                val uri = commandIntent.getStringExtra(PlaybackCommands.EXTRA_SUCCESSOR_URI)
                if (AudioSuccessorPolicy.isEligible(mediaId, uri, activePlayer.currentMediaItem?.mediaId)) {
                    val title = commandIntent.getStringExtra(PlaybackCommands.EXTRA_TITLE)
                        ?.takeIf(String::isNotBlank)
                    if (title != null) {
                        val metadataBuilder = MediaMetadata.Builder().setTitle(title)
                        commandIntent.getStringExtra(PlaybackCommands.EXTRA_ARTIST)
                            ?.takeIf(String::isNotBlank)?.let(metadataBuilder::setArtist)
                        commandIntent.getStringExtra(PlaybackCommands.EXTRA_ARTWORK_URI)
                            ?.takeIf { it.startsWith("https://") || it.startsWith("http://") }
                            ?.let { metadataBuilder.setArtworkUri(Uri.parse(it)) }
                        metadataBuilder.setExtras(android.os.Bundle().apply {
                            putBoolean(PlaybackCommands.EXTRA_AUDIO_ONLY, true)
                        })
                        val item = MediaItem.Builder().setMediaId(mediaId!!).setUri(uri!!)
                            .apply {
                                commandIntent.getStringExtra(PlaybackCommands.EXTRA_SUCCESSOR_MIME)
                                    ?.takeIf(String::isNotBlank)?.let { setMimeType(it) }
                            }
                            .setMediaMetadata(metadataBuilder.build()).build()
                        val headers = parseHeaders(
                            commandIntent.getStringExtra(PlaybackCommands.EXTRA_SUCCESSOR_HEADERS)
                        )
                        val source = DefaultMediaSourceFactory(httpFactory(headers)).createMediaSource(item)
                        activePlayer.addMediaSource(insertIndex, source)
                    }
                }
            }
            return START_NOT_STICKY
        }
        if (commandIntent.action == PlaybackCommands.ACTION_SET_AUDIO_ENGINE_PRESET) {
            audioEnginePreset = AudioEnginePreset.fromId(
                commandIntent.getStringExtra(PlaybackCommands.EXTRA_AUDIO_ENGINE_PRESET)
            )
            customEqGains = null
            audioEnginePrefs.edit().putString("preset", audioEnginePreset.name)
                .remove(PlaybackCommands.EXTRA_CUSTOM_EQ).apply()
            applyAudioPreset()
            return START_NOT_STICKY
        }
        if (commandIntent?.action == PlaybackCommands.ACTION_SET_AUDIO_PREAMP) {
            preampMillibels = commandIntent.getIntExtra(PlaybackCommands.EXTRA_AUDIO_PREAMP, 0)
                .coerceIn(-1_200, 0)
            audioEnginePrefs.edit()
                .putInt(PlaybackCommands.EXTRA_AUDIO_PREAMP, preampMillibels).apply()
            applyAudioPreset()
            return START_NOT_STICKY
        }
        if (commandIntent?.action == PlaybackCommands.ACTION_SET_CUSTOM_EQ) {
            val gains = parseCustomEq(commandIntent.getStringExtra(PlaybackCommands.EXTRA_CUSTOM_EQ))
            if (gains != null) {
                customEqGains = gains
                audioEnginePrefs.edit()
                    .putString(PlaybackCommands.EXTRA_CUSTOM_EQ, gains.joinToString(",")).apply()
                applyAudioPreset()
            }
            return START_NOT_STICKY
        }
        // A sticky service restart has no fresh command intent. Preserve the
        // checkpoint's playWhenReady value so an intentionally paused session
        // remains paused after the stream recipe is rebuilt.
        if (commandIntent?.action == PlaybackCommands.ACTION_STOP_AND_DISMISS ||
            commandIntent?.action == PlaybackCommands.ACTION_PIP_STOP) {
            stopAndRelease()
            return START_NOT_STICKY
        }
        if (commandIntent?.action == PlaybackCommands.ACTION_PIP_PLAY_PAUSE) {
            player?.let { active ->
                if (active.isPlaying) active.pause() else if (active.currentMediaItem != null) active.play()
            }
            return START_NOT_STICKY
        }
        if (commandIntent?.action == PlaybackCommands.ACTION_UPDATE_SPONSOR_SEGMENTS) {
            sponsorSegments = parseSegments(commandIntent.getStringExtra(PlaybackCommands.EXTRA_SPONSOR_SEGMENTS).orEmpty())
            skippedSegments.clear()
            return START_NOT_STICKY
        }
        val videoUri = commandIntent?.getStringExtra(PlaybackCommands.EXTRA_MEDIA_URI)
        if (!videoUri.isNullOrBlank()) {
            val sabrMetadata = SabrPlaybackRegistry.take(
                commandIntent.getStringExtra(PlaybackCommands.EXTRA_SABR_REGISTRY_ID)
            )
            val audioUri = commandIntent.getStringExtra(PlaybackCommands.EXTRA_AUDIO_URI)?.takeIf(String::isNotBlank)
            val title = commandIntent.getStringExtra(PlaybackCommands.EXTRA_TITLE)?.takeIf(String::isNotBlank) ?: "VidxSrot : Peak"
            val artist = commandIntent.getStringExtra(PlaybackCommands.EXTRA_ARTIST)?.takeIf(String::isNotBlank)
            val artworkUri = commandIntent.getStringExtra(PlaybackCommands.EXTRA_ARTWORK_URI)
                ?.takeIf { it.startsWith("https://") || it.startsWith("http://") }
            val mediaId = commandIntent.getStringExtra(PlaybackCommands.EXTRA_MEDIA_ID)?.takeIf(String::isNotBlank) ?: videoUri
            recoveryGeneration += 1L
            recoveryJob?.cancel()
            val activePlayer = player ?: return START_NOT_STICKY
            val audioOnly = commandIntent.getBooleanExtra(PlaybackCommands.EXTRA_AUDIO_ONLY, false)
            audioOnlyActive = audioOnly
            activePlayer.setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA)
                    .setContentType(if (audioOnly) C.AUDIO_CONTENT_TYPE_MUSIC else C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                true
            )
            syncAudioEffects()
            val requestedPosition = commandIntent.getLongExtra(PlaybackCommands.EXTRA_START_POSITION, 0L).coerceAtLeast(0L)
            // The caller supplies the position captured from the failing/replaced stream.
            // Reusing currentPosition for the same mediaId can silently jump to zero after
            // an expired URL has put ExoPlayer into an error/reset state.
            val resumePosition = requestedPosition
            // Commit the exact replacement position with the new recipe before prepare().
            val requestedPlayWhenReady = commandIntent.getBooleanExtra(PlaybackCommands.EXTRA_PLAY_WHEN_READY, true)
            saveCheckpointRecipe(commandIntent, requestedPlayWhenReady, resumePosition)
            val metadataBuilder = MediaMetadata.Builder().setTitle(title)
            artist?.let(metadataBuilder::setArtist)
            artworkUri?.let { metadataBuilder.setArtworkUri(Uri.parse(it)) }
            // Keep the complete stream recipe with the MediaItem so a newly
            // created Activity can reattach without silently dropping DASH audio
            // or the extractor's per-resource request headers.
            val sessionExtras = android.os.Bundle().apply {
                putString(PlaybackCommands.EXTRA_AUDIO_URI, audioUri)
                putString(PlaybackCommands.EXTRA_AUDIO_MIME_TYPE, commandIntent.getStringExtra(PlaybackCommands.EXTRA_AUDIO_MIME_TYPE))
                putString(PlaybackCommands.EXTRA_VIDEO_MIME_TYPE, commandIntent.getStringExtra(PlaybackCommands.EXTRA_VIDEO_MIME_TYPE))
                putString(PlaybackCommands.EXTRA_VIDEO_HEADERS, commandIntent.getStringExtra(PlaybackCommands.EXTRA_VIDEO_HEADERS))
                putString(PlaybackCommands.EXTRA_AUDIO_HEADERS, commandIntent.getStringExtra(PlaybackCommands.EXTRA_AUDIO_HEADERS))
                putString(PlaybackCommands.EXTRA_CAPTIONS, commandIntent.getStringExtra(PlaybackCommands.EXTRA_CAPTIONS))
                putBoolean(PlaybackCommands.EXTRA_AUDIO_ONLY, audioOnly)
                putString(PlaybackCommands.EXTRA_SOURCE_URL, commandIntent.getStringExtra(PlaybackCommands.EXTRA_SOURCE_URL))
                putInt(PlaybackCommands.EXTRA_PREFERRED_HEIGHT, commandIntent.getIntExtra(PlaybackCommands.EXTRA_PREFERRED_HEIGHT, -1))
                putLong(PlaybackCommands.EXTRA_PREFERRED_BITRATE, commandIntent.getLongExtra(PlaybackCommands.EXTRA_PREFERRED_BITRATE, -1L))
                putInt("recovery_attempt_count", 0)
                putInt("recovery_stream_index", -1)
            }
            metadataBuilder.setExtras(sessionExtras)
            val metadata = metadataBuilder.build()
            val captions = parseCaptions(commandIntent.getStringExtra(PlaybackCommands.EXTRA_CAPTIONS))
            val videoItem = MediaItem.Builder().setMediaId(mediaId).setUri(videoUri)
                .apply { commandIntent.getStringExtra(PlaybackCommands.EXTRA_VIDEO_MIME_TYPE)?.takeIf(String::isNotBlank)?.let { setMimeType(it) } }
                .setMediaMetadata(metadata).setSubtitleConfigurations(captions).build()
            val videoHeaders = parseHeaders(commandIntent.getStringExtra(PlaybackCommands.EXTRA_VIDEO_HEADERS))
            val audioHeaders = parseHeaders(commandIntent.getStringExtra(PlaybackCommands.EXTRA_AUDIO_HEADERS))
            val videoFactory = cacheFactory(httpFactory(videoHeaders), videoHeaders)
            // Swarlyx resolves a genuine audio-only rendition into videoUri. Never
            // merge that single-track stream with an optional secondary audio URL:
            // MergingMediaSource is reserved for video + separate DASH/HLS audio.
            // Treating two audio renditions as synchronized video/audio sources can
            // trigger an ExoPlayer source failure during rapid Next-song replacement.
            if (sabrMetadata != null) {
                val source = SabrPlaybackSourceFactory.create(this, sabrMetadata, videoItem)
                activePlayer.setMediaSource(source, resumePosition)
            } else if (audioOnly || audioUri == null) {
                val source = DefaultMediaSourceFactory(videoFactory).createMediaSource(videoItem)
                activePlayer.setMediaSource(source, resumePosition)
            } else {
                val audioItem = MediaItem.Builder().setMediaId("$mediaId:audio").setUri(audioUri)
                    .apply { commandIntent.getStringExtra(PlaybackCommands.EXTRA_AUDIO_MIME_TYPE)?.takeIf(String::isNotBlank)?.let { setMimeType(it) } }
                    .build()
                val videoSource = DefaultMediaSourceFactory(videoFactory).createMediaSource(videoItem)
                val audioSource = DefaultMediaSourceFactory(cacheFactory(httpFactory(audioHeaders), audioHeaders)).createMediaSource(audioItem)
                activePlayer.setMediaSource(MergingMediaSource(videoSource, audioSource), resumePosition)
            }
            activePlayer.prepare()
            activePlayer.playWhenReady = requestedPlayWhenReady
            mainHandler.removeCallbacks(checkpointTicker)
            mainHandler.post(checkpointTicker)
        }
        return if (player?.currentMediaItem != null) START_STICKY else START_NOT_STICKY
    }

    /** Service-owned bounded recovery; signed stream URLs remain transient. */
    private fun recoverCurrentPlayback() {
        val active = player ?: return
        val item = active.currentMediaItem ?: return
        val extras = item.mediaMetadata.extras ?: return
        val sourceUrl = extras.getString(PlaybackCommands.EXTRA_SOURCE_URL)
            ?.takeIf { it.startsWith("https://") || it.startsWith("http://") } ?: return
        val mediaId = item.mediaId
        val audioOnly = extras.getBoolean(PlaybackCommands.EXTRA_AUDIO_ONLY, false)
        val previousAttempt = extras.getInt("recovery_attempt_count", 0).coerceIn(0, StreamRecoveryPolicy.MAX_ATTEMPTS_PER_ITEM)
        if (previousAttempt >= StreamRecoveryPolicy.MAX_ATTEMPTS_PER_ITEM) return
        recoveryJob?.cancel()
        val generation = ++recoveryGeneration
        recoveryJob = recoveryScope.launch {
            val outcome = withContext(Dispatchers.IO) {
                if (audioOnly) extractionRepository.resolveAudioOnly(sourceUrl)
                else extractionRepository.resolve(sourceUrl)
            }
            if (!PlaybackContinuityPolicy.isCurrentRecovery(
                    generation, recoveryGeneration, mediaId, active.currentMediaItem?.mediaId, player === active
                )) return@launch
            val resolved = outcome as? ResolveOutcome.Resolved ?: return@launch
            val streams = resolved.streams
            if (streams.isEmpty()) return@launch
            val preferredHeight = extras.getInt(PlaybackCommands.EXTRA_PREFERRED_HEIGHT, -1).takeIf { it > 0 }
            val preferredBitrate = extras.getLong(PlaybackCommands.EXTRA_PREFERRED_BITRATE, -1L).takeIf { it > 0L }
            val initialIndex = if (audioOnly) AudioStreamSelector.selectIndex(streams, preferredBitrate) else {
                val videoIndices = streams.indices.filter { !streams[it].isAudioOnly && streams[it].url.isNotBlank() }
                val selected = StreamVariantSelector.selectIndex(videoIndices.map(streams::get), preferredHeight)
                videoIndices.getOrNull(selected) ?: -1
            }
            val selectedIndex = if (previousAttempt == 0) initialIndex else {
                // Re-map the previous quality against refreshed results; provider ordering is not stable.
                val base = initialIndex
                if (audioOnly) AudioStreamSelector.fallbackIndex(streams, base) ?: -1
                else StreamVariantSelector.fallbackIndex(streams, base) ?: -1
            }
            val variant = streams.getOrNull(selectedIndex) ?: return@launch
            val nextAttempt = if (previousAttempt == 0) StreamRecoveryPolicy.INITIAL_REFRESH_ATTEMPT
                else StreamRecoveryPolicy.nextFallbackAttemptCount(previousAttempt, true) ?: return@launch
            val refreshedCaptions = org.json.JSONArray().apply { resolved.captions.forEach { track -> put(org.json.JSONObject().apply {
                put("url", track.url); put("mime", track.mimeType); put("language", track.languageTag)
                put("label", track.label); put("auto", track.autoGenerated)
            }) } }.toString()
            // A fresh extractor response can omit captions even when the previous
            // source had working tracks. Keep the previous subtitle recipe in that
            // case; the user's saved language/off preference is applied by the UI.
            val encodedCaptions = PlaybackContinuityPolicy.captionsForRecovery(
                refreshedCaptions.takeIf { resolved.captions.isNotEmpty() },
                extras.getString(PlaybackCommands.EXTRA_CAPTIONS)
            ).orEmpty()
            val updatedExtras = android.os.Bundle(extras).apply {
                putInt("recovery_attempt_count", nextAttempt); putInt("recovery_stream_index", selectedIndex)
                putInt(PlaybackCommands.EXTRA_PREFERRED_HEIGHT, variant.height ?: -1)
                putLong(PlaybackCommands.EXTRA_PREFERRED_BITRATE, variant.bitrate ?: -1L)
                putString(PlaybackCommands.EXTRA_AUDIO_URI, variant.audioUrl)
                putString(PlaybackCommands.EXTRA_AUDIO_MIME_TYPE, variant.audioMimeType)
                putString(PlaybackCommands.EXTRA_VIDEO_MIME_TYPE, variant.mimeType)
                putString(PlaybackCommands.EXTRA_VIDEO_HEADERS, org.json.JSONObject(variant.httpHeaders).toString())
                putString(PlaybackCommands.EXTRA_AUDIO_HEADERS, org.json.JSONObject(variant.audioHeaders).toString())
                putString(PlaybackCommands.EXTRA_CAPTIONS, encodedCaptions)
            }
            val metadata = MediaMetadata.Builder().setTitle(item.mediaMetadata.title)
                .setArtist(item.mediaMetadata.artist).setArtworkUri(item.mediaMetadata.artworkUri)
                .setExtras(updatedExtras).build()
            val replacement = MediaItem.Builder().setMediaId(mediaId).setUri(variant.url)
                .setMediaMetadata(metadata).setSubtitleConfigurations(parseCaptions(encodedCaptions))
                .apply { variant.mimeType?.takeIf(String::isNotBlank)?.let { setMimeType(it) } }.build()
            val videoFactory = cacheFactory(httpFactory(variant.httpHeaders), variant.httpHeaders)
            val source = if (audioOnly || variant.audioUrl.isNullOrBlank()) {
                DefaultMediaSourceFactory(videoFactory).createMediaSource(replacement)
            } else {
                val audioItem = MediaItem.Builder().setMediaId("$mediaId:audio").setUri(variant.audioUrl!!)
                    .apply { variant.audioMimeType?.takeIf(String::isNotBlank)?.let { setMimeType(it) } }.build()
                val videoSource = DefaultMediaSourceFactory(videoFactory).createMediaSource(replacement)
                val audioSource = DefaultMediaSourceFactory(cacheFactory(httpFactory(variant.audioHeaders), variant.audioHeaders)).createMediaSource(audioItem)
                MergingMediaSource(videoSource, audioSource)
            }
            if (!PlaybackContinuityPolicy.isCurrentRecovery(
                    generation, recoveryGeneration, mediaId, active.currentMediaItem?.mediaId, player === active
                )) return@launch
            // Use the latest position even after an error: the user may have
            // scrubbed while extraction was in flight, including back to zero.
            val continuity = PlaybackContinuityPolicy.snapshot(
                active.currentPosition, active.playWhenReady
            )
            active.setMediaSource(source, continuity.positionMs)
            active.prepare()
            active.playWhenReady = continuity.playWhenReady
            PlaybackDiagnostics.record(PlaybackDiagnosticEvent.RECOVERY_REQUESTED)
        }
    }

    private fun syncAudioEffects(audioSessionId: Int = player?.audioSessionId ?: 0) {
        if (!audioOnlyActive || audioSessionId <= 0) {
            audioEffects?.release()
            audioEffects = null
            audioEffectsSessionId = 0
            return
        }
        if (audioEffectsSessionId != audioSessionId) {
            audioEffects?.release()
            audioEffects = AudioEngineEffects(audioSessionId)
            audioEffectsSessionId = audioSessionId
        }
        applyAudioPreset()
    }

    private fun applyAudioPreset() {
        if (!audioOnlyActive) {
            audioEffects?.release()
            audioEffects = null
            audioEffectsSessionId = 0
            return
        }
        customEqGains?.let { audioEffects?.applyCustom(it, preampMillibels) }
            ?: audioEffects?.apply(audioEnginePreset, preampMillibels)
    }
    private fun parseCustomEq(encoded: String?): List<Int>? {
        val values = encoded?.split(',')?.mapNotNull(String::toIntOrNull) ?: return null
        return AudioEqualizerBands.normalize(values)
    }

    private fun persistCheckpointPosition(commitToDisk: Boolean = false) {
        val active = player ?: return
        if (active.currentMediaItem == null ||
            active.playbackState == androidx.media3.common.Player.STATE_ENDED) return
        val editor = checkpointPrefs.edit()
            .putLong("position_ms", active.currentPosition.coerceAtLeast(0L))
            // playWhenReady represents user intent; isPlaying also becomes false
            // transiently while buffering, seeking, or waiting for a network response.
            .putBoolean("was_playing", active.playWhenReady)
        // Periodic writes stay asynchronous. Lifecycle boundaries synchronously
        // flush the final position and play intent before Android reclaims the process.
        if (commitToDisk) editor.commit() else editor.apply()
    }

    private fun saveCheckpointRecipe(source: Intent, wasPlaying: Boolean, positionMs: Long) {
        val mediaId = PlaybackCheckpointPolicy.canonicalMediaId(
            source.getStringExtra(PlaybackCommands.EXTRA_MEDIA_ID)
        ) ?: run {
            checkpointPrefs.edit().clear().apply()
            return
        }
        // Durable checkpoint is intentionally a resolver recipe, not a stream recipe.
        // Signed media URLs, paired audio URLs, request headers and caption endpoints
        // remain in the live player/MediaItem only and are never written to preferences.
        checkpointPrefs.edit().clear()
            .putString("media_id", mediaId)
            .putString("title", source.getStringExtra(PlaybackCommands.EXTRA_TITLE)?.take(256) ?: "YouTube media")
            .putString("artist", source.getStringExtra(PlaybackCommands.EXTRA_ARTIST)?.take(256))
            .putBoolean(PlaybackCommands.EXTRA_AUDIO_ONLY, source.getBooleanExtra(PlaybackCommands.EXTRA_AUDIO_ONLY, false))
            .putLong("position_ms", PlaybackCheckpointPolicy.positionMs(positionMs))
            .putBoolean("was_playing", wasPlaying)
            .apply()
    }

    /**
     * One-time migration for older builds that persisted signed stream URLs and
     * request headers. Retain only stable identity and playback intent, then
     * atomically replace the old preference payload.
     */
    private fun migrateLegacyStreamCheckpoint() {
        val prefs = checkpointPrefs
        val hasLegacySecrets = prefs.contains(PlaybackCommands.EXTRA_MEDIA_URI) ||
            prefs.contains(PlaybackCommands.EXTRA_AUDIO_URI) ||
            prefs.contains(PlaybackCommands.EXTRA_VIDEO_HEADERS) ||
            prefs.contains(PlaybackCommands.EXTRA_AUDIO_HEADERS) ||
            prefs.contains(PlaybackCommands.EXTRA_CAPTIONS)
        if (!hasLegacySecrets) return
        val mediaId = PlaybackCheckpointPolicy.canonicalMediaId(
            prefs.getString(PlaybackCommands.EXTRA_MEDIA_ID, null)
        )
        val editor = prefs.edit().clear()
        if (mediaId != null) {
            editor.putString("media_id", mediaId)
                .putString("title", prefs.getString(PlaybackCommands.EXTRA_TITLE, null)?.take(256) ?: "YouTube media")
                .putString("artist", prefs.getString(PlaybackCommands.EXTRA_ARTIST, null)?.take(256))
                .putBoolean(PlaybackCommands.EXTRA_AUDIO_ONLY,
                    prefs.getBoolean(PlaybackCommands.EXTRA_AUDIO_ONLY, false))
                .putLong("position_ms", PlaybackCheckpointPolicy.positionMs(prefs.getLong("position_ms", 0L)))
                .putBoolean("was_playing", prefs.getBoolean("was_playing", true))
        }
        editor.commit()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        // The last ticker may be up to two seconds old when the user swipes the
        // task away. Flush the live position and playWhenReady before returning.
        persistCheckpointPosition(commitToDisk = true)
        val active = player
        if (active?.currentMediaItem != null &&
            active.playbackState != androidx.media3.common.Player.STATE_IDLE &&
            active.playbackState != androidx.media3.common.Player.STATE_ENDED) {
            // Keep both playing and intentionally paused sessions alive. The
            // notification/session remains the owner until the user explicitly
            // dismisses playback or the system reclaims the process.
            return
        }
        super.onTaskRemoved(rootIntent)
    }

    private fun httpFactory(headers: Map<String, String> = emptyMap()): DataSource.Factory {
        val effectiveHeaders = HttpRequestHeaderPolicy.withYouTubeDefaults(headers)
        val userAgent = effectiveHeaders.entries.firstOrNull {
            it.key.equals("User-Agent", ignoreCase = true)
        }?.value ?: HttpRequestHeaderPolicy.DEFAULT_USER_AGENT
        val requestProperties = effectiveHeaders.filterKeys {
            !it.equals("User-Agent", ignoreCase = true)
        }
        val fallback = DefaultHttpDataSource.Factory()
            .setUserAgent(userAgent)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(30_000)
            .setAllowCrossProtocolRedirects(true)
            .setDefaultRequestProperties(requestProperties)
        // Cronet negotiates HTTP/2 or HTTP/3 when supported; preserve a normal HTTP fallback.
        return runCatching {
            val engine = cronetEngine ?: CronetEngine.Builder(applicationContext)
                .enableQuic(true).build().also { cronetEngine = it }
            CronetDataSource.Factory(engine, cronetExecutor)
                .setUserAgent(userAgent)
                .setConnectionTimeoutMs(15_000)
                .setReadTimeoutMs(30_000)
                .setDefaultRequestProperties(requestProperties)
        }.getOrDefault(fallback)
    }

    private fun cacheFactory(upstream: DataSource.Factory, headers: Map<String, String> = emptyMap()): DataSource.Factory {
        // Avoid persisting responses requested with caller credentials or cookies.
        val credentialed = headers.keys.any {
            it.equals("Cookie", true) || it.equals("Authorization", true) ||
                it.equals("Proxy-Authorization", true)
        }
        if (credentialed) return upstream
        val cache = playbackCache ?: SimpleCache(
            File(cacheDir, "vidxtube-playback-cache"),
            LeastRecentlyUsedCacheEvictor(512L * 1024L * 1024L),
            StandaloneDatabaseProvider(applicationContext)
        ).also { playbackCache = it }
        return CacheDataSource.Factory()
            .setCache(cache)
            .setUpstreamDataSourceFactory(upstream)
            .setCacheKeyFactory { dataSpec -> PlaybackCacheKey.fromUri(dataSpec.uri.toString()) }
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }

    private fun parseCaptions(encoded: String?): List<MediaItem.SubtitleConfiguration> = runCatching {
        val array = org.json.JSONArray(encoded.orEmpty())
        (0 until array.length()).mapNotNull { index ->
            val item = array.optJSONObject(index) ?: return@mapNotNull null
            val url = item.optString("url").takeIf { it.startsWith("https://") || it.startsWith("http://") }
                ?: return@mapNotNull null
            val mime = item.optString("mime")
            if (mime !in setOf(MimeTypes.TEXT_VTT, MimeTypes.APPLICATION_SUBRIP, MimeTypes.APPLICATION_TTML)) return@mapNotNull null
            MediaItem.SubtitleConfiguration.Builder(Uri.parse(url))
                .setMimeType(mime)
                .setLanguage(item.optString("language").takeIf { it.isNotBlank() })
                .setLabel(item.optString("label").takeIf { it.isNotBlank() })
                .setSelectionFlags(if (item.optBoolean("auto")) 0 else C.SELECTION_FLAG_AUTOSELECT)
                .build()
        }
    }.getOrDefault(emptyList())

    private fun parseHeaders(encoded: String?): Map<String, String> = runCatching {
        val json = org.json.JSONObject(encoded.orEmpty())
        buildMap {
            val keys = json.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val value = json.optString(key)
                if (key.isNotBlank() && value.isNotBlank() && key.length <= 128 && value.length <= 4096) put(key, value)
            }
        }
    }.getOrDefault(emptyMap())

    private fun parseSegments(encoded: String): List<Pair<Long, Long>> =
        SponsorSkipPolicy.normalize(encoded.split(';').mapNotNull { item ->
            val values = item.split(',')
            if (values.size != 2) return@mapNotNull null
            val start = values[0].toDoubleOrNull() ?: return@mapNotNull null
            val end = values[1].toDoubleOrNull() ?: return@mapNotNull null
            start to end
        })

    private fun stopAndRelease(clearCheckpoint: Boolean = true) {
        recoveryGeneration += 1L
        recoveryJob?.cancel()
        player?.currentMediaItem?.let { active ->
            checkpointPrefs.edit().putLong("position_ms", player?.currentPosition?.coerceAtLeast(0L) ?: 0L)
                .putBoolean("was_playing", player?.playWhenReady == true).apply()
        }
        mainHandler.removeCallbacks(sponsorTicker)
        mainHandler.removeCallbacks(checkpointTicker)
        if (clearCheckpoint) checkpointPrefs.edit().clear().apply()
        sponsorSegments = emptyList()
        skippedSegments.clear()
        audioEffects?.release()
        audioEffects = null
        audioEffectsSessionId = 0
        player?.run { playWhenReady = false; stop(); clearMediaItems() }
        session?.release(); session = null
        player?.release(); player = null
        stopSelf()
    }

    override fun onDestroy() {
        handoffVolumeAnimator?.cancel()
        handoffVolumeAnimator = null
        // Capture the final live state before stopAndRelease stops/releases ExoPlayer.
        persistCheckpointPosition(commitToDisk = true)
        stopAndRelease(clearCheckpoint = false)
        recoveryGeneration += 1L
        recoveryJob?.cancel()
        recoveryScope.cancel()
        runCatching { playbackCache?.release() }
        playbackCache = null
        runCatching { cronetEngine?.shutdown() }
        cronetEngine = null
        cronetExecutor.shutdown()
        super.onDestroy()
    }
}
