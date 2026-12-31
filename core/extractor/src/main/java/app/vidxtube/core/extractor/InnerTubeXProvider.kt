package app.vidxtube.core.extractor

import android.content.Context
import app.vidxtube.core.model.DeliveryType
import app.vidxtube.core.model.ResolveOutcome
import app.vidxtube.core.model.SabrPlaybackFormat
import app.vidxtube.core.model.SabrPlaybackMetadata
import app.vidxtube.core.model.StreamVariant
import app.vidxtube.core.model.Video
import com.metrolist.innertubex.InnerTube
import com.metrolist.innertubex.extraction.AudioQuality
import com.metrolist.innertubex.extraction.ContentHints
import com.metrolist.innertubex.extraction.PlayableStream
import com.metrolist.innertubex.extraction.YouTubeStreams
import com.metrolist.innertubex.extraction.potoken.WebViewTokenProvider
import com.metrolist.innertubex.sabr.ExperimentalSabrApi
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Base64

/** Last-resort InnerTubeX provider; real SABR bootstrap is handed to Media3 in memory only. */
@OptIn(ExperimentalSabrApi::class)
class InnerTubeXProvider(context: Context) : AudioOnlyExtractionProvider {
    override val id: String = "innertubex"
    private val httpClient = HttpClient(OkHttp)
    private val innerTube = InnerTube(httpClient)
    private val tokenProvider = WebViewTokenProvider(context.applicationContext)
    private val streams = YouTubeStreams(innerTube, tokenProvider = tokenProvider)

    override suspend fun resolve(url: String): ResolveOutcome = resolveInternal(url, wantVideo = true)

    override suspend fun resolveAudioOnly(url: String): ResolveOutcome = resolveInternal(url, wantVideo = false)

    private suspend fun resolveInternal(url: String, wantVideo: Boolean): ResolveOutcome = withContext(Dispatchers.IO) {
        try {
            YouTubeUrlValidator.requireValid(url)
            val videoId = Regex("(?:youtu\\.be/|youtube\\.com/(?:watch\\?.*v=|shorts/|embed/))([A-Za-z0-9_-]{11})")
                .find(url)?.groupValues?.get(1)
                ?: return@withContext ResolveOutcome.Failed("InnerTubeX could not identify the YouTube video ID.", false)
            val hints = ContentHints(wantVideo = wantVideo, sabrFirst = true)
                .withStreamCapabilities(allowHls = true, allowSabr = true, allowBoundedRange = true, allowProgressive = true)
            val playable = streams.resolve(videoId, hints, AudioQuality.AUTO)
            val source = playable.stream
            val details = source.mediaMetadata
            val video = Video(
                id = source.videoId,
                title = details?.title?.takeIf { it.isNotBlank() } ?: "YouTube video",
                channelId = details?.channelId,
                channelName = details?.author,
                thumbnailUrl = details?.thumbnails?.firstOrNull()?.url,
                durationSeconds = details?.durationSeconds,
                viewCount = details?.viewCount?.replace(",", "")?.toLongOrNull(),
                url = url
            )
            when (playable) {
                is PlayableStream.Hls -> ResolveOutcome.Resolved(video, listOf(
                    StreamVariant(playable.url, source.mimeType ?: "application/x-mpegURL",
                        source.videoHeight, source.bitrate?.toLong(), false,
                        deliveryType = DeliveryType.HLS, codec = source.codecs, httpHeaders = source.headers)
                ), id)
                is PlayableStream.Direct -> {
                    val directVideo = source.videoUrl
                    val variant = if (!directVideo.isNullOrBlank()) {
                        StreamVariant(
                            url = directVideo, mimeType = source.videoMimeType, height = source.videoHeight,
                            bitrate = source.videoBitrate?.toLong(), isAudioOnly = false,
                            audioUrl = source.audioUrl, audioMimeType = source.mimeType,
                            audioBitrate = source.bitrate?.toLong(), deliveryType = DeliveryType.DASH_MERGED,
                            codec = source.videoCodecs, audioCodec = source.codecs,
                            httpHeaders = source.headers, audioHeaders = source.headers
                        )
                    } else {
                        StreamVariant(
                            url = source.audioUrl, mimeType = source.mimeType, height = source.videoHeight,
                            bitrate = source.bitrate?.toLong(),
                            isAudioOnly = source.mimeType?.startsWith("audio/") == true,
                            deliveryType = DeliveryType.PROGRESSIVE, codec = source.codecs,
                            httpHeaders = source.headers
                        )
                    }
                    ResolveOutcome.Resolved(video, listOf(variant), id)
                }
                is PlayableStream.Sabr -> {
                    val bootstrap = playable.bootstrap
                    val audio = SabrPlaybackFormat(
                        itag = bootstrap.audioFormat.itag, mimeType = bootstrap.mimeType,
                        codecs = source.codecs, width = null, height = null, bitrate = source.bitrate,
                        audioTrackId = bootstrap.audioTrackId, language = null, isDrc = bootstrap.isDrc,
                        durationMs = bootstrap.durationMs,
                        sampleRate = source.sampleRate, lastModified = bootstrap.audioFormat.lastModified,
                        xtags = bootstrap.audioFormat.xtags
                    )
                    val videoFormats = bootstrap.videoVariants.map { rendition ->
                        SabrPlaybackFormat(
                            itag = rendition.format.itag, mimeType = rendition.mimeType,
                            codecs = source.videoCodecs, width = rendition.width, height = rendition.height,
                            bitrate = rendition.bitrate, audioTrackId = null, language = null, isDrc = false,
                            durationMs = bootstrap.durationMs,
                            lastModified = rendition.format.lastModified, xtags = rendition.format.xtags
                        )
                    }.ifEmpty {
                        val selected = bootstrap.selectedVideoFormat
                        if (selected == null) emptyList() else listOf(
                            SabrPlaybackFormat(
                                itag = selected.itag,
                                mimeType = bootstrap.selectedVideoMimeType ?: source.videoMimeType,
                                codecs = source.videoCodecs,
                                width = bootstrap.selectedVideoWidth ?: source.videoWidth,
                                height = bootstrap.selectedVideoHeight ?: source.videoHeight,
                                bitrate = bootstrap.selectedVideoBitrate ?: source.videoBitrate,
                                audioTrackId = null, language = null, isDrc = false,
                                durationMs = bootstrap.durationMs,
                                lastModified = selected.lastModified,
                                xtags = selected.xtags
                            )
                        )
                    }
                    val suppliedPoToken = bootstrap.poToken
                    val sabr = try {
                        SabrPlaybackMetadata(
                            endpoint = bootstrap.serverAbrStreamingUrl,
                            encodedStreamerConfig = Base64.getUrlEncoder().withoutPadding()
                                .encodeToString(bootstrap.videoPlaybackUstreamerConfig),
                            formats = listOf(audio) + videoFormats,
                            requiresProofOfOriginToken = suppliedPoToken == null,
                            durationMs = bootstrap.durationMs,
                            isDynamic = false,
                            videoId = bootstrap.videoId,
                            clientNameId = bootstrap.clientName,
                            clientVersion = bootstrap.clientVersion,
                            requestUserAgent = bootstrap.requestUserAgent,
                            requestOrigin = bootstrap.requestOrigin,
                            poToken = suppliedPoToken
                        )
                    } finally {
                        suppliedPoToken?.fill(0)
                    }
                    val audioOnly = bootstrap.selectedVideoFormat == null
                    val variant = StreamVariant(
                        url = "sabr://vod/${bootstrap.videoId}",
                        mimeType = if (audioOnly) bootstrap.mimeType else bootstrap.selectedVideoMimeType ?: source.videoMimeType,
                        height = if (audioOnly) null else bootstrap.selectedVideoHeight ?: source.videoHeight,
                        bitrate = if (audioOnly) source.bitrate?.toLong()
                            else (bootstrap.selectedVideoBitrate ?: source.videoBitrate)?.toLong(),
                        isAudioOnly = audioOnly,
                        audioMimeType = bootstrap.mimeType,
                        audioBitrate = source.bitrate?.toLong(),
                        deliveryType = DeliveryType.PROGRESSIVE,
                        codec = source.videoCodecs,
                        audioCodec = source.codecs
                    )
                    ResolveOutcome.Resolved(video, listOf(variant), id, sabr = sabr)
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            val message = error.message?.takeIf { it.isNotBlank() } ?: error.javaClass.simpleName
            ResolveOutcome.Failed("InnerTubeX fallback: $message", true)
        }
    }
}
