package app.vidxtube.core.sabr.session

import app.vidxtube.core.model.SabrPlaybackMetadata
import app.vidxtube.core.sabr.media.SabrResponseBatch
import app.vidxtube.core.sabr.media.SabrUmpResponseProcessor
import app.vidxtube.core.sabr.protocol.SabrAbrState
import app.vidxtube.core.sabr.protocol.SabrClientInfo
import app.vidxtube.core.sabr.protocol.SabrFormatSelection
import app.vidxtube.core.sabr.protocol.SabrPlaybackRequest
import app.vidxtube.core.sabr.protocol.SabrPlaybackRequestEncoder
import app.vidxtube.core.sabr.protocol.SabrPoTokenProvider
import java.util.Base64
import okhttp3.OkHttpClient

/**
 * Starts one real UMP playback request from extractor-supplied SABR metadata.
 * This coordinator deliberately does not invent proof tokens, cookies, client
 * identities, or undocumented request fields.
 */
class SabrPlaybackSessionCoordinator(
    private val tokenProvider: SabrPoTokenProvider?,
    private val transport: SabrHttpTransport = SabrHttpTransport(
        OkHttpClient.Builder().followRedirects(false).followSslRedirects(false).build()
    )
) {
    data class InitialResponse(
        val responseCode: Int,
        val responseContentType: String,
        val batch: SabrResponseBatch
    )

    suspend fun start(
        videoId: String,
        metadata: SabrPlaybackMetadata,
        clientInfo: SabrClientInfo,
        audioItag: Int,
        videoItag: Int?,
        positionMs: Long,
        processor: SabrUmpResponseProcessor
    ): InitialResponse {
        require(videoId.matches(Regex("[A-Za-z0-9_-]{11}"))) { "Invalid YouTube video ID" }
        require(positionMs >= 0L) { "Playback position must not be negative" }
        require(metadata.endpoint.startsWith("https://")) { "SABR endpoint must use HTTPS" }

        val audio = metadata.formats.firstOrNull { it.itag == audioItag && it.isAudio }
            ?: throw IllegalArgumentException("Selected SABR audio format is not present in the extracted manifest")
        if (videoItag != null) {
            require(metadata.formats.any { it.itag == videoItag && it.isVideo }) {
                "Selected SABR video format is not present in the extracted manifest"
            }
        }
        // Keep the selection tied to the real manifest; no arbitrary itag fallback.
        require(audio.itag == audioItag)

        val token = if (metadata.requiresProofOfOriginToken) {
            val provider = tokenProvider
                ?: throw SabrSessionUnavailableException("This SABR session requires a supported proof-token provider")
            provider.mintFor(videoId)
                ?: throw SabrSessionUnavailableException("No supported proof token is available for this playback session")
        } else null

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
            sessionContexts = processor.snapshotForNextRequest().contexts,
            poToken = token
        )
        val body = SabrPlaybackRequestEncoder.encode(request)
        val transportRequest = SabrTransportContract.buildRequest(
            streamingUrl = metadata.endpoint,
            requestNumber = processor.snapshotForNextRequest().transport.nextRequestNumber,
            protobufBody = body
        )
        val response = transport.execute(transportRequest, processor)
        return InitialResponse(
            responseCode = response.statusCode,
            responseContentType = response.contentType,
            batch = response.stream
        )
    }
}

/** Signals that SABR cannot be started without unsupported authentication material. */
class SabrSessionUnavailableException(
    message: String,
    cause: Throwable? = null
) : IllegalStateException(message, cause)
