package app.vidxtube.core.extractor

import android.content.Context
import app.vidxtube.core.model.DeliveryType
import app.vidxtube.core.model.ResolveOutcome
import app.vidxtube.core.model.StreamVariant
import app.vidxtube.core.model.Video
import com.metrolist.innertubex.InnerTube
import com.metrolist.innertubex.extraction.AudioQuality
import com.metrolist.innertubex.extraction.ContentHints
import com.metrolist.innertubex.extraction.PlayableStream
import com.metrolist.innertubex.extraction.YouTubeStreams
import com.metrolist.innertubex.extraction.potoken.WebViewTokenProvider
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Last-resort extraction provider backed by InnerTubeX.
 *
 * SABR is deliberately not advertised to the current Media3 resolver yet:
 * the native dual-track MediaSource adapter is a separate integration step.
 * This provider therefore requests direct/HLS formats only, while retaining
 * InnerTubeX's real Android BotGuard token provider for supported token flows.
 */
class InnerTubeXProvider(context: Context) : ExtractionProvider {
    override val id: String = "innertubex"

    private val httpClient = HttpClient(OkHttp)
    private val innerTube = InnerTube(httpClient)
    private val tokenProvider = WebViewTokenProvider(context.applicationContext)
    private val streams = YouTubeStreams(innerTube, tokenProvider = tokenProvider)

    override suspend fun resolve(url: String): ResolveOutcome = withContext(Dispatchers.IO) {
        try {
            YouTubeUrlValidator.requireValid(url)
            val videoId = Regex("(?:youtu\\.be/|youtube\\.com/(?:watch\\?.*v=|shorts/|embed/))([A-Za-z0-9_-]{11})")
                .find(url)?.groupValues?.get(1)
                ?: return@withContext ResolveOutcome.Failed("InnerTubeX could not identify the YouTube video ID.", false)

            val hints = ContentHints(wantVideo = true, sabrFirst = false)
                .withStreamCapabilities(
                    allowHls = true,
                    allowSabr = false,
                    allowBoundedRange = true,
                    allowProgressive = true
                )
            val playable = streams.resolve(videoId, hints, AudioQuality.AUTO)
            val source = playable.stream
            val metadata = source.mediaMetadata
            val title = metadata?.title?.takeIf { it.isNotBlank() } ?: "YouTube video"
            val video = Video(
                id = source.videoId,
                title = title,
                channelId = metadata?.channelId,
                channelName = metadata?.author,
                thumbnailUrl = metadata?.thumbnails?.firstOrNull()?.url,
                durationSeconds = metadata?.durationSeconds,
                viewCount = metadata?.viewCount?.replace(",", "")?.toLongOrNull(),
                url = url
            )

            val variant = when (playable) {
                is PlayableStream.Hls -> StreamVariant(
                    url = playable.url,
                    mimeType = source.mimeType ?: "application/x-mpegURL",
                    height = source.videoHeight,
                    bitrate = source.bitrate?.toLong(),
                    isAudioOnly = false,
                    deliveryType = DeliveryType.HLS,
                    codec = source.codecs,
                    httpHeaders = source.headers
                )
                is PlayableStream.Direct -> {
                    val videoUrl = source.videoUrl
                    if (!videoUrl.isNullOrBlank()) {
                        StreamVariant(
                            url = videoUrl,
                            mimeType = source.videoMimeType,
                            height = source.videoHeight,
                            bitrate = source.videoBitrate?.toLong(),
                            isAudioOnly = false,
                            audioUrl = source.audioUrl,
                            audioMimeType = source.mimeType,
                            audioBitrate = source.bitrate?.toLong(),
                            deliveryType = DeliveryType.DASH_MERGED,
                            codec = source.videoCodecs,
                            audioCodec = source.codecs,
                            httpHeaders = source.headers,
                            audioHeaders = source.headers
                        )
                    } else {
                        StreamVariant(
                            url = source.audioUrl,
                            mimeType = source.mimeType,
                            height = source.videoHeight,
                            bitrate = source.bitrate?.toLong(),
                            isAudioOnly = source.mimeType?.startsWith("audio/") == true,
                            deliveryType = DeliveryType.PROGRESSIVE,
                            codec = source.codecs,
                            httpHeaders = source.headers
                        )
                    }
                }
                is PlayableStream.Sabr -> return@withContext ResolveOutcome.Failed(
                    "InnerTubeX selected SABR, but the Media3 SABR source adapter is not enabled for this build.",
                    true
                )
            }
            ResolveOutcome.Resolved(video, listOf(variant), id)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            val message = error.message?.takeIf { it.isNotBlank() } ?: error.javaClass.simpleName
            ResolveOutcome.Failed("InnerTubeX fallback: $message", true)
        }
    }
}
