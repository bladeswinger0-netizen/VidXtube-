package app.vidxtube.core.sabr.session

import app.vidxtube.core.model.SabrPlaybackMetadata
import app.vidxtube.core.sabr.media.SabrUmpResponseProcessor
import app.vidxtube.core.sabr.media.CompletedSabrSegment
import app.vidxtube.core.sabr.media.SabrSegmentPipe
import app.vidxtube.core.sabr.protocol.DecodedReloadPlayerResponse
import app.vidxtube.core.sabr.protocol.DecodedPrewarmConnection
import app.vidxtube.core.sabr.protocol.DecodedSabrError
import app.vidxtube.core.sabr.protocol.ReloadPlaybackContextMetadata
import app.vidxtube.core.sabr.protocol.SabrAbrState
import app.vidxtube.core.sabr.protocol.SabrClientInfo
import app.vidxtube.core.sabr.protocol.SabrFormatSelection
import app.vidxtube.core.sabr.protocol.SabrFormatId
import app.vidxtube.core.model.SabrPlaybackFormat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import app.vidxtube.core.sabr.protocol.SabrPlaybackRequest
import app.vidxtube.core.sabr.protocol.SabrPlaybackRequestEncoder
import app.vidxtube.core.sabr.protocol.SabrPoTokenProvider
import java.util.Base64
import okhttp3.OkHttpClient

data class SabrReloadMaterial(
    /** Video identity is repeated in adapter output to prevent cross-video session reuse. */
    val videoId: String,
    val metadata: SabrPlaybackMetadata,
    val audioItag: Int,
    val videoItag: Int?
)

/**
 * Treats reload adapter output as untrusted until its endpoint, selected formats,
 * and opaque streamer configuration have passed bounded validation.
 */
internal object SabrSessionVideoIdentity {
    fun validate(expectedVideoId: String, policyVideoId: String?) {
        require(expectedVideoId.matches(Regex("[A-Za-z0-9_-]{11}"))) {
            "Invalid active SABR video ID"
        }
        if (policyVideoId != null && policyVideoId != expectedVideoId) {
            throw SabrSessionUnavailableException(
                "SABR next-request policy belongs to a different playback video"
            )
        }
    }
}

internal object SabrReloadMaterialValidator {
    private const val MAX_FORMATS = 256
    private const val MAX_CONFIG_BASE64_CHARS = 512 * 1024
    private const val MAX_CONFIG_BYTES = 384 * 1024

    fun validate(material: SabrReloadMaterial, expectedVideoId: String) {
        if (!expectedVideoId.matches(Regex("[A-Za-z0-9_-]{11}")) ||
            material.videoId != expectedVideoId
        ) {
            throw SabrSessionUnavailableException("Reloaded SABR material belongs to a different playback video")
        }
        val metadata = material.metadata
        val endpoint = try { java.net.URI(metadata.endpoint) } catch (error: Exception) {
            throw SabrSessionUnavailableException("Reloaded SABR endpoint is invalid", error)
        }
        val host = endpoint.host?.lowercase(java.util.Locale.ROOT).orEmpty()
        if (!endpoint.scheme.equals("https", true) || host.isBlank() ||
            !(host == "googlevideo.com" || host.endsWith(".googlevideo.com")) ||
            endpoint.rawUserInfo != null || endpoint.rawFragment != null
        ) {
            throw SabrSessionUnavailableException("Reloaded SABR endpoint failed HTTPS host validation")
        }
        if (metadata.formats.isEmpty() || metadata.formats.size > MAX_FORMATS) {
            throw SabrSessionUnavailableException("Reloaded SABR format inventory is empty or exceeds its limit")
        }
        if (material.audioItag <= 0 || material.videoItag?.let { it <= 0 || it == material.audioItag } == true) {
            throw SabrSessionUnavailableException("Reloaded SABR format selection is invalid")
        }
        val audio = metadata.formats.firstOrNull { it.itag == material.audioItag }
        if (audio == null || !audio.isAudio || audio.isVideo) {
            throw SabrSessionUnavailableException("Reloaded SABR audio format is not present in the refreshed inventory")
        }
        val video = material.videoItag?.let { itag -> metadata.formats.firstOrNull { it.itag == itag } }
        if (material.videoItag != null && (video == null || !video.isVideo)) {
            throw SabrSessionUnavailableException("Reloaded SABR video format is not present in the refreshed inventory")
        }
        val config = metadata.streamerConfigBase64()
        if (config != null) {
            if (config.length > MAX_CONFIG_BASE64_CHARS) {
                throw SabrSessionUnavailableException("Reloaded SABR streamer configuration exceeds its encoded limit")
            }
            val decoded = try { Base64.getDecoder().decode(config) } catch (error: IllegalArgumentException) {
                throw SabrSessionUnavailableException("Reloaded SABR streamer configuration is invalid", error)
            }
            if (decoded.size > MAX_CONFIG_BYTES) {
                throw SabrSessionUnavailableException("Reloaded SABR streamer configuration exceeds its decoded limit")
            }
        }
    }
}

/** Adapter must issue a normal supported /player request with reloadPlaybackContext. */
fun interface SabrPlayerResponseReloader {
    suspend fun reload(videoId: String, context: ReloadPlaybackContextMetadata): SabrReloadMaterial?
}

/**
 * Initial UMP coordinator plus bounded part-46 recovery. The app must inject a
 * supported player-response adapter; this class never fabricates tokens/client identity.
 */
class SabrPlaybackSessionCoordinator(
    private val tokenProvider: SabrPoTokenProvider?,
    private val transport: SabrHttpTransport = SabrHttpTransport(
        OkHttpClient.Builder().followRedirects(false).followSslRedirects(false).build()
    ),
    private val onesiePrewarmer: SabrOnesiePrewarmer? = null
) {
    data class InitialResponse(
        val responseCode: Int,
        val responseContentType: String,
        val batch: SabrStreamPumpResult,
        val reloadCount: Int = 0
    )

    suspend fun start(
        videoId: String,
        metadata: SabrPlaybackMetadata,
        clientInfo: SabrClientInfo,
        audioItag: Int,
        videoItag: Int?,
        positionMs: Long,
        processor: SabrUmpResponseProcessor,
        onSegment: ((CompletedSabrSegment) -> Unit)? = null
    ): InitialResponse {
        require(videoId.matches(Regex("[A-Za-z0-9_-]{11}"))) { "Invalid YouTube video ID" }
        processor.bindToVideo(videoId)
        require(positionMs >= 0L) { "Playback position must not be negative" }
        require(metadata.endpoint.startsWith("https://")) { "SABR endpoint must use HTTPS" }

        val audio = metadata.formats.firstOrNull { it.itag == audioItag && it.isAudio }
            ?: throw IllegalArgumentException("Selected SABR audio format is not present in the extracted manifest")
        if (videoItag != null) {
            require(metadata.formats.any { it.itag == videoItag && it.isVideo }) {
                "Selected SABR video format is not present in the extracted manifest"
            }
        }
        require(audio.itag == audioItag)

        val token = if (metadata.requiresProofOfOriginToken) {
            val provider = tokenProvider
                ?: throw SabrSessionUnavailableException("This SABR session requires a supported proof-token provider")
            val supplied = provider.mintFor(videoId)
                ?: throw SabrSessionUnavailableException("No supported proof token is available for this playback session")
            try {
                if (supplied.isEmpty() || supplied.size > SabrPlaybackRequest.MAX_PO_TOKEN_BYTES) {
                    throw SabrSessionUnavailableException("The proof-token provider returned an invalid token size")
                }
                supplied.copyOf()
            } finally {
                // The provider transfers this one-shot buffer to the coordinator.
                supplied.fill(0)
            }
        } else null

        // Keep the coordinator-owned credential only through request serialization.
        // This finally also covers malformed config, snapshot and request validation.
        val (body, nextRequestNumber) = try {
            val snapshot = processor.snapshotForNextRequest()
            val config = metadata.streamerConfigBase64()?.let { encoded ->
                try {
                    Base64.getDecoder().decode(encoded)
                } catch (error: IllegalArgumentException) {
                    throw SabrSessionUnavailableException("SABR streamer configuration is invalid", error)
                }
            } ?: ByteArray(0)

            val request = SabrPlaybackRequest(
                clientInfo = clientInfo,
                abrState = SabrAbrState(playerTimeMs = positionMs),
                formats = SabrFormatSelection(audioItag = audioItag, videoItag = videoItag),
                ustreamerConfig = config,
                sessionContexts = snapshot.contexts,
                poToken = token
            )
            SabrPlaybackRequestEncoder.encode(request) to snapshot.transport.nextRequestNumber
        } finally {
            token?.fill(0)
        }
        val transportRequest = SabrTransportContract.buildRequest(
            streamingUrl = metadata.endpoint,
            requestNumber = nextRequestNumber,
            protobufBody = body
        )
        val response = transport.execute(transportRequest, processor, onSegment)
        response.stream.controlParts
            .filterIsInstance<DecodedPrewarmConnection>()
            .asSequence()
            .mapNotNull { it.metadata.url }
            .firstOrNull()
            ?.let { advertisedUrl -> onesiePrewarmer?.prewarmAsync(advertisedUrl) }
        return InitialResponse(response.statusCode, response.contentType, response.stream)
    }

    /**
     * Opens a live streaming session and returns immediately with one bounded pipe
     * per selected track. Media3 can begin reading while the UMP response is still
     * arriving; the producer remains owned by the returned session.
     */
    fun openStreamingSession(
        scope: CoroutineScope,
        videoId: String,
        metadata: SabrPlaybackMetadata,
        clientInfo: SabrClientInfo,
        audioItag: Int,
        videoItag: Int?,
        positionMs: Long,
        processor: SabrUmpResponseProcessor,
        playbackPositionMs: (() -> Long)? = null,
        isPlaybackActive: (() -> Boolean)? = null,
        reloader: SabrPlayerResponseReloader? = null,
        maxReloadAttempts: Int = DEFAULT_MAX_RELOAD_ATTEMPTS
    ): SabrStreamingSession {
        require(audioItag != videoItag) { "Audio and video formats must use distinct itags" }
        val selectedItags = buildList {
            add(audioItag)
            videoItag?.let(::add)
        }
        val pipes = selectedItags.associateWith { itag ->
            SabrSegmentPipe(formatId = SabrFormatId(itag = itag))
        }
        require((playbackPositionMs == null) == (isPlaybackActive == null)) {
            "Live playback position and active-state callbacks must be supplied together"
        }
        val producer = scope.async {
            if (playbackPositionMs != null && isPlaybackActive != null) {
                startStreamingWithPolicy(
                    videoId = videoId,
                    metadata = metadata,
                    clientInfo = clientInfo,
                    audioItag = audioItag,
                    videoItag = videoItag,
                    initialPositionMs = positionMs,
                    playbackPositionMs = playbackPositionMs,
                    isPlaybackActive = isPlaybackActive,
                    processor = processor,
                    trackPipes = pipes,
                    reloader = reloader,
                    maxReloadAttempts = maxReloadAttempts
                )
            } else {
                startStreaming(
                    videoId = videoId,
                    metadata = metadata,
                    clientInfo = clientInfo,
                    audioItag = audioItag,
                    videoItag = videoItag,
                    positionMs = positionMs,
                    processor = processor,
                    trackPipes = pipes
                )
            }
        }
        return SabrStreamingSession(pipes, producer)
    }

    /**
     * Policy-driven multi-round producer. One persistent set of track pipes is
     * shared by every HTTP round; only the response-local parser buffers reset
     * between rounds. Pipes are completed only when playback is explicitly
     * inactive or the server supplies no actionable next-request policy.
     *
     * Playback position must be supplied by the owning player. A fixed position
     * is accepted for compatibility, but callers should pass a live position
     * supplier so readahead decisions follow actual playback.
     */
    suspend fun startStreamingWithPolicy(
        videoId: String,
        metadata: SabrPlaybackMetadata,
        clientInfo: SabrClientInfo,
        audioItag: Int,
        videoItag: Int?,
        initialPositionMs: Long,
        playbackPositionMs: () -> Long,
        isPlaybackActive: () -> Boolean,
        processor: SabrUmpResponseProcessor,
        trackPipes: Map<Int, SabrSegmentPipe>,
        pollIntervalMs: Long = DEFAULT_POLICY_POLL_INTERVAL_MS,
        maxRounds: Int = DEFAULT_MAX_STREAMING_ROUNDS,
        reloader: SabrPlayerResponseReloader? = null,
        maxReloadAttempts: Int = DEFAULT_MAX_RELOAD_ATTEMPTS
    ): InitialResponse {
        require(pollIntervalMs in 50L..5_000L) { "Invalid SABR policy polling interval" }
        require(maxRounds in 1..MAX_STREAMING_ROUNDS) { "Invalid SABR streaming round limit" }
        require(maxReloadAttempts in 0..MAX_RELOAD_ATTEMPTS) { "Invalid reload attempt limit" }
        require(initialPositionMs >= 0L) { "Playback position must not be negative" }
        require(audioItag in trackPipes) { "A bounded pipe is required for the selected audio format" }
        if (videoItag != null) require(videoItag in trackPipes) {
            "A bounded pipe is required for the selected video format"
        }
        require(trackPipes.keys.all { it == audioItag || it == videoItag }) {
            "Only pipes for selected audio/video formats may be attached"
        }

        var rounds = 0
        var activeMetadata = metadata
        var activeAudioItag = audioItag
        var activeVideoItag = videoItag
        val reloadLifecycle = SabrReloadLifecycle(maxReloadAttempts)
        var latest: InitialResponse? = null
        var lastRequestStartedNanos = System.nanoTime()
        var lastDataNanos = lastRequestStartedNanos
        var roundProducedSegment = false
        val onSegment: (CompletedSabrSegment) -> Unit = { segment ->
            roundProducedSegment = true
            val itag = segment.header.formatId?.itag
                ?: throw IllegalStateException("SABR media segment is missing its format identifier")
            val destination = trackPipes[itag]
                ?: throw IllegalStateException("SABR response contains an unselected format segment: $itag")
            lastDataNanos = System.nanoTime()
            try {
                destination.offer(segment) { Thread.currentThread().isInterrupted }
            } catch (error: InterruptedException) {
                Thread.currentThread().interrupt()
                throw java.io.InterruptedIOException("Interrupted while handing SABR media to Media3")
            }
        }

        try {
            while (isPlaybackActive()) {
                if (rounds > 0) {
                    val snapshot = processor.snapshotForNextRequest()
                    SabrSessionVideoIdentity.validate(videoId, snapshot.policies.nextRequest?.videoId)
                    val policy = snapshot.policies.nextRequest ?: break
                    val now = System.nanoTime()
                    val elapsedRequestMs = ((now - lastRequestStartedNanos).coerceAtLeast(0L)) / 1_000_000L
                    val elapsedDataMs = ((now - lastDataNanos).coerceAtLeast(0L)) / 1_000_000L
                    if (SabrRequestPolicyEvaluator.shouldCancelForNoData(snapshot.policies.cancellation, elapsedDataMs)) {
                        throw SabrSessionUnavailableException("SABR stream exceeded the server's no-data timeout")
                    }
                    val hasTrigger = policy.targetAudioReadaheadMs != null ||
                        policy.targetVideoReadaheadMs != null ||
                        policy.maxTimeSinceLastRequestMs != null
                    if (!hasTrigger) break

                    val position = playbackPositionMs()
                    require(position >= 0L) { "Playback position must not be negative" }
                    val decision = SabrRequestPolicyEvaluator.evaluate(
                        policy,
                        SabrRequestObservation(
                            audioReadaheadMs = processor.completedReadaheadMs(audioItag, position),
                            videoReadaheadMs = videoItag?.let { processor.completedReadaheadMs(it, position) },
                            elapsedSinceLastRequestMs = elapsedRequestMs
                        )
                    )
                    when (decision) {
                        SabrRequestDecision.REQUEST_FOR_AUDIO_READAHEAD,
                        SabrRequestDecision.REQUEST_FOR_VIDEO_READAHEAD,
                        SabrRequestDecision.REQUEST_FOR_MAX_REQUEST_INTERVAL -> Unit
                        SabrRequestDecision.WAIT_FOR_BACKOFF,
                        SabrRequestDecision.WAIT_FOR_MORE_READAHEAD_DATA -> {
                            delay(pollIntervalMs)
                            continue
                        }
                        SabrRequestDecision.REQUEST_INITIAL,
                        SabrRequestDecision.SUPPRESS_INITIAL_REQUEST -> break
                    }
                }

                val position = if (rounds == 0) initialPositionMs else playbackPositionMs()
                require(position >= 0L) { "Playback position must not be negative" }
                lastRequestStartedNanos = System.nanoTime()
                roundProducedSegment = false
                var retryAttempt = 0
                while (true) {
                    try {
                        latest = start(
                            videoId = videoId,
                            metadata = activeMetadata,
                            clientInfo = clientInfo,
                            audioItag = activeAudioItag,
                            videoItag = activeVideoItag,
                            positionMs = position,
                            processor = processor,
                            onSegment = onSegment
                        )
                        break
                    } catch (error: java.io.IOException) {
                        kotlinx.coroutines.currentCoroutineContext().ensureActive()
                        // Retry only connection failures before any media bytes have
                        // entered the track pipes. Replaying a partially delivered
                        // round could duplicate or reorder media segments.
                        if (roundProducedSegment || retryAttempt >= MAX_TRANSIENT_RETRIES) throw error
                        delay(transientRetryDelayMs(retryAttempt))
                        retryAttempt++
                    }
                }
                validateStreamingRound(latest!!, processor)
                val reloadDirective = latest!!.batch.controlParts
                    .filterIsInstance<DecodedReloadPlayerResponse>()
                    .firstOrNull()
                if (reloadDirective != null) {
                    reloadLifecycle.requireReload()
                    if (reloader == null || reloadLifecycle.remainingAttempts == 0) {
                        reloadLifecycle.exhaust()
                        throw SabrTerminalException(
                            if (reloader == null) SabrTerminalException.Reason.MISSING_RELOADER
                            else SabrTerminalException.Reason.RELOAD_BUDGET_EXHAUSTED,
                            "SABR reload cannot proceed without an adapter or remaining retry budget"
                        )
                    }
                    var replacement: SabrReloadMaterial? = null
                    var lastReloadError: Throwable? = null
                    while (reloadLifecycle.state == SabrReloadLifecycle.State.RELOAD_REQUIRED) {
                        reloadLifecycle.beginReload()
                        // Fence the old response generation before waiting or issuing a replacement request.
                        processor.invalidateGenerationForReload()
                        val backoffMs = processor.snapshotForNextRequest()
                            .policies.nextRequest?.backoffTimeMs?.toLong() ?: 0L
                        if (backoffMs > 0L) delay(backoffMs)
                        try {
                            replacement = reloader.reload(videoId, reloadDirective.metadata)
                            if (replacement == null) {
                                lastReloadError = SabrSessionUnavailableException(
                                    "The configured player reloader returned no refreshed playback material"
                                )
                            } else {
                                SabrReloadMaterialValidator.validate(replacement!!, videoId)
                                SabrReloadTrackValidator.validate(
                                    currentMetadata = activeMetadata,
                                    refreshed = replacement!!,
                                    audioItag = activeAudioItag,
                                    videoItag = activeVideoItag
                                )
                                reloadLifecycle.succeed()
                                break
                            }
                        } catch (error: Throwable) {
                            kotlinx.coroutines.currentCoroutineContext().ensureActive()
                            if (error is SabrTerminalException) throw error
                            lastReloadError = error
                        }
                        reloadLifecycle.retryOrExhaust()
                    }
                    if (replacement == null || reloadLifecycle.state != SabrReloadLifecycle.State.ACTIVE) {
                        throw SabrTerminalException(
                            SabrTerminalException.Reason.RELOAD_FAILED,
                            "SABR player-response reload attempts were exhausted",
                            lastReloadError
                        )
                    }
                    activeMetadata = replacement!!.metadata
                    // Track IDs are deliberately immutable while Media3 owns the attached pipes.
                    activeAudioItag = audioItag
                    activeVideoItag = videoItag
                    processor.prepareForNextRequest()
                }
                rounds++
                if (rounds >= maxRounds && isPlaybackActive()) {
                    throw SabrSessionUnavailableException("SABR streaming round safety limit reached")
                }
                processor.prepareForNextRequest()
            }

            val completed = latest ?: throw SabrSessionUnavailableException(
                "SABR playback ended before the initial streaming request"
            )
            trackPipes.values.forEach(SabrSegmentPipe::finish)
            return completed
        } catch (error: Throwable) {
            trackPipes.values.forEach { it.fail(error) }
            throw error
        }
    }

    suspend fun startStreaming(
        videoId: String,
        metadata: SabrPlaybackMetadata,
        clientInfo: SabrClientInfo,
        audioItag: Int,
        videoItag: Int?,
        positionMs: Long,
        processor: SabrUmpResponseProcessor,
        trackPipes: Map<Int, SabrSegmentPipe>
    ): InitialResponse {
        require(audioItag in trackPipes) { "A bounded pipe is required for the selected audio format" }
        if (videoItag != null) require(videoItag in trackPipes) {
            "A bounded pipe is required for the selected video format"
        }
        require(trackPipes.keys.all { it == audioItag || it == videoItag }) {
            "Only pipes for selected audio/video formats may be attached"
        }
        return try {
            val result = start(
                videoId, metadata, clientInfo, audioItag, videoItag, positionMs, processor,
                onSegment = { segment ->
                    val itag = segment.header.formatId?.itag
                        ?: throw IllegalStateException("SABR media segment is missing its format identifier")
                    val destination = trackPipes[itag]
                        ?: throw IllegalStateException("SABR response contains an unselected format segment: $itag")
                    try { destination.offer(segment) { Thread.currentThread().isInterrupted } }
                    catch (error: InterruptedException) {
                        Thread.currentThread().interrupt()
                        throw java.io.InterruptedIOException("Interrupted while handing SABR media to Media3")
                    }
                }
            )
            trackPipes.values.forEach(SabrSegmentPipe::finish)
            result
        } catch (error: Throwable) {
            trackPipes.values.forEach { it.fail(error) }
            throw error
        }
    }

    /** Fail closed for decoded controls that require an adapter or authorization. */
    private fun validateStreamingRound(
        response: InitialResponse,
        processor: SabrUmpResponseProcessor
    ) {
        if (response.batch.controlParts.any { it is DecodedSabrError }) {
            throw SabrSessionUnavailableException("The SABR server returned a playback error")
        }
        if (processor.snapshotForNextRequest().lifecycle.redirect != null) {
            throw SabrSessionUnavailableException(
                "This SABR round requested a redirect that requires explicit endpoint authorization"
            )
        }
    }

    /**
     * Reload parts invalidate bytes from that response. Response buffers are reset,
     * while session contexts/policies and monotonically increasing request numbers survive.
     */
    suspend fun startWithReload(
        videoId: String,
        initialMetadata: SabrPlaybackMetadata,
        clientInfo: SabrClientInfo,
        initialAudioItag: Int,
        initialVideoItag: Int?,
        positionMs: Long,
        processor: SabrUmpResponseProcessor,
        reloader: SabrPlayerResponseReloader,
        maxReloadAttempts: Int = DEFAULT_MAX_RELOAD_ATTEMPTS
    ): InitialResponse {
        require(maxReloadAttempts in 0..MAX_RELOAD_ATTEMPTS) { "Invalid reload attempt limit" }
        var metadata = initialMetadata
        var audioItag = initialAudioItag
        var videoItag = initialVideoItag
        var reloads = 0
        while (true) {
            val response = start(videoId, metadata, clientInfo, audioItag, videoItag, positionMs, processor)
            val directive = response.batch.controlParts
                .filterIsInstance<DecodedReloadPlayerResponse>()
                .firstOrNull()
                ?: return response.copy(reloadCount = reloads)
            if (reloads >= maxReloadAttempts) {
                throw SabrSessionUnavailableException("SABR player-response reload budget exhausted")
            }
            val replacement = reloader.reload(videoId, directive.metadata)
                ?: throw SabrSessionUnavailableException("The configured player reloader could not refresh SABR playback")
            SabrReloadMaterialValidator.validate(replacement, videoId)
            metadata = replacement.metadata
            audioItag = replacement.audioItag
            videoItag = replacement.videoItag
            processor.prepareForNextRequest()
            reloads++
        }
    }

    companion object {
        const val DEFAULT_MAX_RELOAD_ATTEMPTS = 2
        const val MAX_RELOAD_ATTEMPTS = 2
        const val DEFAULT_POLICY_POLL_INTERVAL_MS = 250L
        const val DEFAULT_MAX_STREAMING_ROUNDS = 128
        const val MAX_STREAMING_ROUNDS = 512
        const val MAX_TRANSIENT_RETRIES = 2

        /** Bounded SmartTube-inspired backoff for pre-media transport failures. */
        fun transientRetryDelayMs(attempt: Int): Long {
            require(attempt in 0 until MAX_TRANSIENT_RETRIES) { "Invalid transient retry attempt" }
            return 250L shl attempt
        }
    }
}

open class SabrSessionUnavailableException(
    message: String,
    cause: Throwable? = null
) : IllegalStateException(message, cause)
