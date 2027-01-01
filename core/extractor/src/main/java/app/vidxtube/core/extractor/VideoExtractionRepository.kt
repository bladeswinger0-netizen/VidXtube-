package app.vidxtube.core.extractor

import app.vidxtube.core.model.DeliveryType
import app.vidxtube.core.model.CaptionTrack
import app.vidxtube.core.model.ResolveOutcome
import app.vidxtube.core.model.StreamVariant
import app.vidxtube.core.model.StreamChapter
import app.vidxtube.core.model.StoryboardPreview
import app.vidxtube.core.model.Video
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.Locale
import java.net.URI
import android.content.Context
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem

interface ExtractionProvider {
    val id: String
    suspend fun resolve(url: String): ResolveOutcome
}

/** Providers that can request a genuinely audio-only upstream representation. */
interface AudioOnlyExtractionProvider : ExtractionProvider {
    suspend fun resolveAudioOnly(url: String): ResolveOutcome
}

class ExtractionCircuitBreaker(
    private val failureThreshold: Int = 3,
    private val cooldownMs: Long = 15 * 60_000L,
    private val clockMs: () -> Long = { System.nanoTime() / 1_000_000L }
) {
    private val lock = Any()
    private var consecutiveRetryableFailures = 0
    private var openUntilMs = 0L

    init {
        require(failureThreshold > 0)
        require(cooldownMs > 0L)
    }

    fun shouldAttemptPrimary(): Boolean = synchronized(lock) {
        if (consecutiveRetryableFailures < failureThreshold) return@synchronized true
        if (clockMs() < openUntilMs) return@synchronized false
        consecutiveRetryableFailures = 0
        openUntilMs = 0L
        true
    }

    fun recordPrimarySuccess() = synchronized(lock) {
        consecutiveRetryableFailures = 0
        openUntilMs = 0L
    }

    fun recordRetryablePrimaryFailure() = synchronized(lock) {
        if (consecutiveRetryableFailures < failureThreshold) consecutiveRetryableFailures++
        if (consecutiveRetryableFailures >= failureThreshold) {
            val now = clockMs()
            openUntilMs = if (now > Long.MAX_VALUE - cooldownMs) Long.MAX_VALUE else now + cooldownMs
        }
    }
}

class VideoExtractionRepository(
    private val primary: ExtractionProvider,
    private val fallback: ExtractionProvider? = null,
    private val circuitBreaker: ExtractionCircuitBreaker = ExtractionCircuitBreaker(),
    private val tertiary: ExtractionProvider? = null
) {
    suspend fun resolve(url: String): ResolveOutcome = withContext(Dispatchers.IO) {
        val secondary = fallback
        if (!circuitBreaker.shouldAttemptPrimary()) {
            val reason = "Primary extractor circuit is open after repeated retryable failures."
            return@withContext if (secondary != null) resolveFallback(url, secondary, reason)
            else resolveTertiary(url, reason)
        }

        val first = try { primary.resolve(url) } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            ResolveOutcome.Failed(error.message ?: error.javaClass.simpleName, error is IOException)
        }
        when (first) {
            is ResolveOutcome.Resolved -> {
                if (first.streams.any { it.url.isNotBlank() }) {
                    circuitBreaker.recordPrimarySuccess()
                    first
                } else {
                    circuitBreaker.recordRetryablePrimaryFailure()
                    val reason = "Primary extractor returned no playable streams."
                    if (secondary != null) resolveFallback(url, secondary, reason)
                    else resolveTertiary(url, reason)
                }
            }
            is ResolveOutcome.Failed -> {
                if (first.retryable) circuitBreaker.recordRetryablePrimaryFailure()
                if (!first.retryable) first
                else if (secondary != null) resolveFallback(url, secondary, first.message)
                else resolveTertiary(url, first.message)
            }
        }
    }

    private suspend fun resolveFallback(
        url: String,
        secondary: ExtractionProvider,
        primaryMessage: String
    ): ResolveOutcome = try {
        when (val second = secondary.resolve(url)) {
            is ResolveOutcome.Resolved -> if (second.streams.any { it.url.isNotBlank() }) second
                else resolveTertiary(url, "$primaryMessage\nFallback (${secondary.id}) returned no playable streams.")
            is ResolveOutcome.Failed -> {
                val combined = "$primaryMessage\nFallback (${secondary.id}): ${second.message}"
                if (second.retryable) resolveTertiary(url, combined)
                else ResolveOutcome.Failed(combined, false)
            }
        }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        val combined = "$primaryMessage\nFallback (${secondary.id}): ${error.message ?: error.javaClass.simpleName}"
        if (error is IOException) resolveTertiary(url, combined)
        else ResolveOutcome.Failed(combined, false)
    }

    private suspend fun resolveTertiary(url: String, previousMessage: String): ResolveOutcome {
        val provider = tertiary ?: return ResolveOutcome.Failed(previousMessage, true)
        return try {
            when (val result = provider.resolve(url)) {
                is ResolveOutcome.Resolved -> result
                is ResolveOutcome.Failed -> ResolveOutcome.Failed(
                    "$previousMessage\nFallback (${provider.id}): ${result.message}",
                    result.retryable
                )
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            ResolveOutcome.Failed(
                "$previousMessage\nFallback (${provider.id}): ${error.message ?: error.javaClass.simpleName}",
                error is IOException
            )
        }
    }

    suspend fun resolveAudioOnly(url: String): ResolveOutcome = withContext(Dispatchers.IO) {
        suspend fun attemptAudio(provider: ExtractionProvider): ResolveOutcome = try {
            if (provider is AudioOnlyExtractionProvider) provider.resolveAudioOnly(url)
            else provider.resolve(url)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            ResolveOutcome.Failed(error.message ?: error.javaClass.simpleName, error is IOException)
        }

        fun hasAudioOnly(outcome: ResolveOutcome): Boolean =
            (outcome as? ResolveOutcome.Resolved)?.streams?.any {
                it.isAudioOnly && it.url.isNotBlank()
            } == true

        fun noAudioMessage(outcome: ResolveOutcome): String = when (outcome) {
            is ResolveOutcome.Resolved -> "No genuine audio-only stream was returned."
            is ResolveOutcome.Failed -> outcome.message
        }

        suspend fun tryTertiary(previousMessage: String): ResolveOutcome {
            val provider = tertiary ?: return ResolveOutcome.Failed(previousMessage, true)
            val result = attemptAudio(provider)
            if (hasAudioOnly(result)) return result
            return ResolveOutcome.Failed(
                "$previousMessage\nFallback (${provider.id}): ${noAudioMessage(result)}",
                (result as? ResolveOutcome.Failed)?.retryable ?: false
            )
        }

        val secondary = fallback
        val primaryAllowed = circuitBreaker.shouldAttemptPrimary()
        if (!primaryAllowed) {
            if (secondary == null) {
                return@withContext tryTertiary("Primary extractor circuit is open.")
            }
            val fallbackResult = attemptAudio(secondary)
            if (hasAudioOnly(fallbackResult)) return@withContext fallbackResult
            if (fallbackResult is ResolveOutcome.Failed && !fallbackResult.retryable) {
                return@withContext ResolveOutcome.Failed(
                    "Primary extractor circuit is open. Fallback (${secondary.id}): ${fallbackResult.message}",
                    false
                )
            }
            return@withContext tryTertiary(
                "Primary extractor circuit is open. Fallback (${secondary.id}): ${noAudioMessage(fallbackResult)}"
            )
        }

        val primaryResult = attemptAudio(primary)
        if (hasAudioOnly(primaryResult)) {
            circuitBreaker.recordPrimarySuccess()
            return@withContext primaryResult
        }
        if ((primaryResult as? ResolveOutcome.Failed)?.retryable == true) {
            circuitBreaker.recordRetryablePrimaryFailure()
        }
        if (primaryResult is ResolveOutcome.Failed && !primaryResult.retryable) {
            return@withContext primaryResult
        }

        val secondaryResult = if (secondary != null) attemptAudio(secondary) else null
        if (secondaryResult != null && hasAudioOnly(secondaryResult)) {
            return@withContext secondaryResult
        }
        if (secondaryResult is ResolveOutcome.Failed && !secondaryResult.retryable) {
            return@withContext ResolveOutcome.Failed(
                "Audio-only resolution failed. ${primary.id}: ${noAudioMessage(primaryResult)} " +
                    "${secondary?.id ?: "fallback"}: ${secondaryResult.message}",
                false
            )
        }

        val primaryMessage = "${primary.id}: ${noAudioMessage(primaryResult)}"
        val secondaryMessage = secondary?.let { "${it.id}: ${noAudioMessage(secondaryResult!!)}" }
        val previous = listOfNotNull(primaryMessage, secondaryMessage).joinToString(" ")
        tryTertiary("Audio-only resolution failed. $previous")
    }

}

/** NewPipe-backed resolver with progressive, HLS and paired DASH renditions. */
class NewPipeProvider : ExtractionProvider {
    override val id: String = "newpipe"

    override suspend fun resolve(url: String): ResolveOutcome = withContext(Dispatchers.IO) {
        try {
            YouTubeUrlValidator.requireValid(url)
            NewPipeRuntime.initialize()
            val info = StreamInfo.getInfo(ServiceList.YouTube, url)
            val variants = buildList {
                info.videoStreams.asSequence()
                    .filter { !it.isVideoOnly && it.isUrl && it.content.isNotBlank() }
                    .forEach { stream ->
                        add(StreamVariant(
                            url = stream.content,
                            mimeType = stream.format?.mimeType,
                            height = stream.height.takeIf { it > 0 },
                            bitrate = stream.bitrate.takeIf { it > 0 }?.toLong(),
                            isAudioOnly = false,
                            deliveryType = DeliveryType.PROGRESSIVE,
                            codec = stream.codec,
                            frameRate = stream.fps.takeIf { it > 0 },
                            width = stream.width.takeIf { it > 0 }
                        ))
                    }

                info.audioStreams.asSequence()
                    .filter { it.isUrl && it.content.isNotBlank() }
                    .forEach { stream ->
                        add(StreamVariant(
                            url = stream.content,
                            mimeType = stream.format?.mimeType,
                            height = null,
                            bitrate = stream.averageBitrate.takeIf { it > 0 }?.toLong(),
                            isAudioOnly = true,
                            deliveryType = DeliveryType.PROGRESSIVE,
                            audioCodec = stream.codec
                        ))
                    }

                // DASH video-only resources are not playable alone. Pair each
                // rendition only with an audio track using the same media container.
                info.videoOnlyStreams.asSequence()
                    .filter { it.isUrl && it.content.isNotBlank() }
                    .forEach { stream ->
                        val matchingAudio = info.audioStreams.asSequence()
                            .filter { it.isUrl && it.content.isNotBlank() }
                            .filter { MediaFormatCompatibility.canMerge(
                                stream.format?.mimeType, it.format?.mimeType,
                                stream.codec, it.codec
                            ) }
                            .maxByOrNull { it.averageBitrate }
                        if (matchingAudio != null) {
                            add(StreamVariant(
                                url = stream.content,
                                mimeType = stream.format?.mimeType,
                                height = stream.height.takeIf { it > 0 },
                                bitrate = stream.bitrate.takeIf { it > 0 }?.toLong(),
                                isAudioOnly = false,
                                audioUrl = matchingAudio.content,
                                audioMimeType = matchingAudio.format?.mimeType,
                                audioBitrate = matchingAudio.averageBitrate.takeIf { it > 0 }?.toLong(),
                                deliveryType = DeliveryType.DASH_MERGED,
                                codec = stream.codec,
                                audioCodec = matchingAudio.codec,
                                frameRate = stream.fps.takeIf { it > 0 },
                                width = stream.width.takeIf { it > 0 }
                            ))
                        }
                    }
            }.distinctBy { Triple(it.height, it.url, it.audioUrl) }
                .sortedWith(compareByDescending<StreamVariant> { it.height ?: 0 }.thenByDescending { it.bitrate ?: 0L })

            val dash = info.dashMpdUrl?.takeIf { it.startsWith("https://") || it.startsWith("http://") }
            // Keep ordinary resolution on the playback-critical path. SABR metadata
            // discovery is opt-in until its token/reload/MediaSource path is supported.
            val hls = info.hlsUrl?.takeIf { it.startsWith("https://") || it.startsWith("http://") }
            // Preserve the manifest URLs as adaptive sources. Media3 selects
            // the DASH/HLS representations at runtime; fixed renditions remain
            // available as explicit quality fallbacks in the quality menu.
            val streams = buildList {
                if (dash != null) {
                    add(StreamVariant(
                        url = dash,
                        mimeType = "application/dash+xml",
                        height = null,
                        bitrate = null,
                        isAudioOnly = false,
                        deliveryType = DeliveryType.DASH
                    ))
                }
                if (hls != null) {
                    add(StreamVariant(
                        url = hls,
                        mimeType = "application/x-mpegURL",
                        height = null,
                        bitrate = null,
                        isAudioOnly = false,
                        deliveryType = DeliveryType.HLS
                    ))
                }
                addAll(variants)
            }

            if (streams.isEmpty()) {
                ResolveOutcome.Failed("No compatible progressive, DASH or HLS stream was returned by the extractor.", false)
            } else {
                val video = Video(
                    id = info.id,
                    title = info.name,
                    channelId = info.uploaderUrl?.substringAfter("/channel/", "")
                        ?.substringBefore("/")?.takeIf { it.matches(Regex("UC[A-Za-z0-9_-]{20,}")) },
                    channelName = info.uploaderName,
                    thumbnailUrl = info.thumbnails.firstOrNull()?.url,
                    durationSeconds = info.duration.takeIf { it >= 0L },
                    publishedAtEpochMs = info.uploadDate?.instant?.toEpochMilli(),
                    viewCount = info.viewCount.takeIf { it >= 0L },
                    url = info.url
                )
                val related = info.relatedItems.asSequence()
                    .filterIsInstance<StreamInfoItem>()
                    .mapNotNull { item ->
                        val relatedUrl = item.url.takeIf { it.startsWith("http") } ?: return@mapNotNull null
                        val relatedId = Regex("(?:youtu\\.be/|youtube\\.com/(?:watch\\?v=|shorts/|embed/))([A-Za-z0-9_-]{11})")
                            .find(relatedUrl)?.groupValues?.get(1) ?: relatedUrl
                        val relatedChannelId = item.uploaderUrl?.substringAfter("/channel/", "")
                            ?.substringBefore("/")?.takeIf { it.matches(Regex("UC[A-Za-z0-9_-]{20,}")) }
                        Video(
                            id = relatedId, title = item.name, channelId = relatedChannelId,
                            channelName = item.uploaderName.takeIf { it.isNotBlank() },
                            thumbnailUrl = item.thumbnails.firstOrNull()?.url,
                            durationSeconds = item.duration.takeIf { it >= 0L },
                            publishedAtEpochMs = item.uploadDate?.instant?.toEpochMilli(),
                            viewCount = item.viewCount.takeIf { it >= 0L }, url = relatedUrl
                        )
                    }.distinctBy { it.id }.take(24).toList()
                val captions = info.subtitles.asSequence()
                    .filter { it.isUrl && it.content.isNotBlank() }
                    .mapNotNull { subtitle ->
                        val mime = subtitle.format?.mimeType ?: when (subtitle.extension.lowercase(Locale.ROOT)) {
                            "vtt" -> "text/vtt"
                            "srt" -> "application/x-subrip"
                            "ttml", "xml" -> "application/ttml+xml"
                            else -> null
                        } ?: return@mapNotNull null
                        if (mime !in setOf("text/vtt", "application/x-subrip", "application/ttml+xml")) return@mapNotNull null
                        CaptionTrack(
                            url = subtitle.content, mimeType = mime,
                            languageTag = subtitle.languageTag,
                            label = subtitle.displayLanguageName + if (subtitle.isAutoGenerated) " (auto)" else "",
                            autoGenerated = subtitle.isAutoGenerated
                        )
                    }.distinctBy { it.languageTag to it.mimeType }.take(40).toList()
                val storyboard = info.previewFrames.asSequence()
                    .mapNotNull { frameset ->
                        val urls = frameset.urls
                        if (urls.isEmpty() || frameset.frameWidth <= 0 || frameset.frameHeight <= 0 ||
                            frameset.totalCount < 0 || frameset.durationPerFrame <= 0 ||
                            frameset.framesPerPageX <= 0 || frameset.framesPerPageY <= 0) null
                        else StoryboardPreview(
                            urls = urls,
                            frameWidth = frameset.frameWidth,
                            frameHeight = frameset.frameHeight,
                            totalCount = frameset.totalCount,
                            durationPerFrameMs = frameset.durationPerFrame,
                            framesPerPageX = frameset.framesPerPageX,
                            framesPerPageY = frameset.framesPerPageY
                        )
                    }
                    .maxByOrNull { it.frameWidth.toLong() * it.frameHeight.toLong() }
                val chapters = info.streamSegments.asSequence()
                    .filter { it.startTimeSeconds >= 0 && it.title.isNotBlank() }
                    .map { segment ->
                        StreamChapter(
                            title = segment.title.trim(),
                            startTimeSeconds = segment.startTimeSeconds,
                            channelName = segment.channelName?.takeIf { it.isNotBlank() },
                            previewUrl = segment.previewUrl?.takeIf { it.startsWith("https://") || it.startsWith("http://") }
                        )
                    }
                    .distinctBy { it.startTimeSeconds }
                    .sortedBy { it.startTimeSeconds }
                    .toList()
                ResolveOutcome.Resolved(video, streams, id, related, captions, chapters, storyboard)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            val message = error.message?.takeIf { it.isNotBlank() } ?: error.javaClass.simpleName
            ResolveOutcome.Failed(message, isFallbackEligible(error))
        }
    }

    private fun isFallbackEligible(error: Throwable): Boolean {
        val message = (error.message ?: "").lowercase(Locale.ROOT)
        // Alternate extractor can help with transient transport and extractor
        // compatibility failures. Do not retry content that is explicitly gone,
        // private, or unavailable.
        if (listOf("private video", "video unavailable", "has been removed", "age-restricted", "members-only")
                .any(message::contains)) return false
        return error is IOException || listOf(
            "timeout", "temporarily unavailable", "connection reset", "connection refused",
            "extract", "parsing", "unsupported"
        ).any(message::contains)
    }
}

/**
 * yt-dlp Android 0.18.1 bundles QuickJS support. Enable yt-dlp's current
 * YouTube challenge scripts through the official EJS GitHub component source.
 * Keep these arguments centralized so the runtime contract is covered by tests.
 */
internal object YtDlpExtractionOptions {
    val arguments: List<String> = listOf(
        "--no-warnings",
        "--no-playlist",
        "--js-runtimes", "quickjs",
        "--remote-components", "ejs:github"
    )
}

/**
 * yt-dlp Android adapter. Reflection isolates the app from wrapper API changes
 * while using its documented getInfo(YoutubeDLRequest) path. It does not add
 * cookies, spoof identity, or attempt to bypass access restrictions.
 */
class YtDlpFallbackProvider(private val context: Context) : ExtractionProvider {
    override val id: String = "yt-dlp"

    private fun isHttpUrl(value: String?): Boolean = runCatching {
        val uri = URI(value ?: return false)
        (uri.scheme.equals("https", true) || uri.scheme.equals("http", true)) &&
            !uri.host.isNullOrBlank()
    }.getOrDefault(false)

    override suspend fun resolve(url: String): ResolveOutcome = withContext(Dispatchers.IO) {
        try {
            YouTubeUrlValidator.requireValid(url)
            val root = Class.forName("com.yausername.youtubedl_android.YoutubeDL")
            val singleton = root.getMethod("getInstance").invoke(null)
            YtDlpRuntimeBootstrap.initialize(root, singleton, context.applicationContext)

            val requestClass = Class.forName("com.yausername.youtubedl_android.YoutubeDLRequest")
            val request = requestClass.getConstructor(String::class.java).newInstance(url)
            val addOption = requestClass.getMethod("addOption", String::class.java)
            YtDlpExtractionOptions.arguments.forEach { addOption.invoke(request, it) }
            val getInfo = root.getMethod("getInfo", requestClass)
            val info = getInfo.invoke(singleton, request)
                ?: throw IllegalStateException("yt-dlp returned no video information")

            fun property(target: Any, name: String): Any? = target.javaClass.methods
                .firstOrNull { it.name == "get$name" && it.parameterTypes.isEmpty() }
                ?.invoke(target)
            fun string(target: Any, name: String): String? = property(target, name)?.toString()?.takeIf { it.isNotBlank() && it != "null" }
            fun number(target: Any, name: String): Long = (property(target, name) as? Number)?.toLong()
                ?: property(target, name)?.toString()?.toLongOrNull() ?: 0L
            fun headers(target: Any): Map<String, String> {
                val raw = property(target, "HttpHeaders") as? Map<*, *> ?: return emptyMap()
                return raw.entries.mapNotNull { (key, value) ->
                    val k = key?.toString()?.takeIf { it.isNotBlank() && it.length <= 128 } ?: return@mapNotNull null
                    val v = value?.toString()?.takeIf { it.isNotBlank() && it.length <= 4096 } ?: return@mapNotNull null
                    k to v
                }.toMap()
            }
            fun mime(ext: String?, isVideo: Boolean): String? = when (ext?.lowercase(Locale.ROOT)) {
                "mp4", "m4v" -> if (isVideo) "video/mp4" else "audio/mp4"
                "webm" -> if (isVideo) "video/webm" else "audio/webm"
                "m4a" -> "audio/mp4"
                "opus", "ogg" -> "audio/ogg"
                "mp3" -> "audio/mpeg"
                else -> null
            }

            val rawFormats = property(info, "Formats") as? Iterable<*> ?: emptyList<Any>()
            data class F(
                val url: String, val height: Int, val bitrate: Long, val mime: String?,
                val video: Boolean, val audio: Boolean, val headers: Map<String, String>,
                val videoCodec: String?, val audioCodec: String?, val fps: Int, val width: Int
            )
            val parsed = rawFormats.mapNotNull { raw ->
                val item = raw ?: return@mapNotNull null
                val mediaUrl = string(item, "Url")?.takeIf(::isHttpUrl) ?: return@mapNotNull null
                val vcodec = string(item, "Vcodec") ?: "none"
                val acodec = string(item, "Acodec") ?: "none"
                val hasVideo = vcodec != "none"
                val hasAudio = acodec != "none"
                F(mediaUrl, number(item, "Height").toInt().coerceAtLeast(0),
                    (number(item, "Tbr").takeIf { it > 0 } ?: number(item, "Abr")) * 1000L,
                    mime(string(item, "Ext"), hasVideo), hasVideo, hasAudio, headers(item),
                    vcodec.takeIf { hasVideo }, acodec.takeIf { hasAudio },
                    number(item, "Fps").toInt().coerceAtLeast(0), number(item, "Width").toInt().coerceAtLeast(0))
            }
            val streams = buildList {
                parsed.filter { !it.video && it.audio }.forEach { format ->
                    add(StreamVariant(format.url, format.mime, null, format.bitrate, true,
                        deliveryType = DeliveryType.PROGRESSIVE, codec = format.videoCodec,
                        audioCodec = format.audioCodec, frameRate = format.fps.takeIf { it > 0 },
                        width = format.width.takeIf { it > 0 }, httpHeaders = format.headers))
                }
                parsed.filter { it.video && it.audio }.forEach { format ->
                    add(StreamVariant(format.url, format.mime, format.height, format.bitrate, false,
                        deliveryType = DeliveryType.PROGRESSIVE, httpHeaders = format.headers))
                }
                parsed.filter { it.video && !it.audio }.forEach { video ->
                    val matchingAudio = parsed.asSequence()
                        .filter { !it.video && it.audio }
                        .filter {
                            MediaFormatCompatibility.canMerge(
                                video.mime, it.mime, video.videoCodec, it.audioCodec
                            )
                        }
                        .maxByOrNull { it.bitrate }
                    if (matchingAudio != null) {
                        add(StreamVariant(video.url, video.mime, video.height, video.bitrate, false,
                            audioUrl = matchingAudio.url, audioMimeType = matchingAudio.mime,
                            audioBitrate = matchingAudio.bitrate, deliveryType = DeliveryType.DASH_MERGED,
                            codec = video.videoCodec, audioCodec = matchingAudio.audioCodec,
                            frameRate = video.fps.takeIf { it > 0 }, width = video.width.takeIf { it > 0 },
                            httpHeaders = video.headers, audioHeaders = matchingAudio.headers))
                    }
                }
            }.distinctBy { it.url to it.audioUrl }
                .sortedWith(compareByDescending<StreamVariant> { it.height ?: 0 }.thenByDescending { it.bitrate ?: 0L })
            if (streams.isEmpty()) return@withContext ResolveOutcome.Failed(
                "yt-dlp returned no compatible direct media formats; trying the SABR-capable provider may still succeed.",
                true
            )

            val uploadDate = string(info, "UploadDate")?.let { date ->
                runCatching { java.time.LocalDate.parse(date, java.time.format.DateTimeFormatter.BASIC_ISO_DATE)
                    .atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli() }.getOrNull()
            }
            val video = Video(
                id = string(info, "Id") ?: url,
                title = string(info, "Title") ?: "Untitled video",
                channelId = string(info, "ChannelId") ?: string(info, "UploaderId"),
                channelName = string(info, "Channel") ?: string(info, "Uploader"),
                thumbnailUrl = string(info, "Thumbnail")?.takeIf(::isHttpUrl),
                durationSeconds = number(info, "Duration").takeIf { it > 0L },
                publishedAtEpochMs = uploadDate,
                viewCount = number(info, "ViewCount").takeIf { it > 0L },
                url = string(info, "WebpageUrl")?.takeIf(::isHttpUrl) ?: url
            )
            ResolveOutcome.Resolved(video, streams, id)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            val rootCause = error.cause ?: error
            ResolveOutcome.Failed(
                "yt-dlp fallback: ${ExtractionDiagnostics.safeMessage(rootCause)}",
                rootCause is IOException
            )
        }
    }
}
