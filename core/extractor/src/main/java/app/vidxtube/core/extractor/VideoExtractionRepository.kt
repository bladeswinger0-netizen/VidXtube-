package app.vidxtube.core.extractor

import app.vidxtube.core.model.DeliveryType
import app.vidxtube.core.model.AudioStreamHealthPolicy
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
import android.content.Context
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem

interface ExtractionProvider {
    val id: String
    suspend fun resolve(url: String): ResolveOutcome
}

class VideoExtractionRepository(
    private val primary: ExtractionProvider,
    private val fallback: ExtractionProvider? = null
) {
    suspend fun resolve(url: String): ResolveOutcome = withContext(Dispatchers.IO) {
        val first = try { primary.resolve(url) } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            ResolveOutcome.Failed(error.message ?: error.javaClass.simpleName, error is IOException)
        }
        when (first) {
            is ResolveOutcome.Resolved -> first
            is ResolveOutcome.Failed -> {
                if (YouTubeAccessFailurePolicy.shouldStopExtractorCascade(first.message)) {
                    return@withContext ResolveOutcome.Failed(YouTubeAccessFailurePolicy.userMessage, false)
                }
                val secondary = fallback
                if (first.retryable && secondary != null) {
                    try {
                        when (val second = secondary.resolve(url)) {
                            is ResolveOutcome.Resolved -> second
                            is ResolveOutcome.Failed -> if (YouTubeAccessFailurePolicy.shouldStopExtractorCascade(second.message)) {
                                ResolveOutcome.Failed(YouTubeAccessFailurePolicy.userMessage, false)
                            } else ResolveOutcome.Failed(
                                "${first.message}\nFallback (${secondary.id}): ${second.message}",
                                second.retryable
                            )
                        }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (error: Exception) {
                        ResolveOutcome.Failed(
                            "${first.message}\nFallback (${secondary.id}): ${error.message ?: error.javaClass.simpleName}",
                            error is IOException
                        )
                    }
                } else first
            }
        }
    }

    suspend fun resolveAudioOnly(url: String): ResolveOutcome = withContext(Dispatchers.IO) {
        suspend fun attempt(provider: ExtractionProvider): ResolveOutcome = try {
            provider.resolve(url)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            ResolveOutcome.Failed(error.message ?: error.javaClass.simpleName, error is IOException)
        }

        fun hasAudioOnly(outcome: ResolveOutcome): Boolean =
            (outcome as? ResolveOutcome.Resolved)?.streams
                ?.let(AudioStreamHealthPolicy::filterPlayableAudio)
                ?.isNotEmpty() == true

        val primaryResult = attempt(primary)
        if (hasAudioOnly(primaryResult)) return@withContext primaryResult
        if ((primaryResult as? ResolveOutcome.Failed)?.message
                ?.let(YouTubeAccessFailurePolicy::shouldStopExtractorCascade) == true) {
            return@withContext ResolveOutcome.Failed(YouTubeAccessFailurePolicy.userMessage, false)
        }

        val secondary = fallback ?: return@withContext when (primaryResult) {
            is ResolveOutcome.Resolved -> ResolveOutcome.Failed(
                "The primary extractor did not return a genuine audio-only stream.", false
            )
            is ResolveOutcome.Failed -> primaryResult
        }

        // Audio-only mode must try the configured fallback even when the primary
        // provider returned video successfully but omitted audio-only formats.
        val fallbackResult = attempt(secondary)
        if (hasAudioOnly(fallbackResult)) return@withContext fallbackResult
        if ((fallbackResult as? ResolveOutcome.Failed)?.message
                ?.let(YouTubeAccessFailurePolicy::shouldStopExtractorCascade) == true) {
            return@withContext ResolveOutcome.Failed(YouTubeAccessFailurePolicy.userMessage, false)
        }

        val primaryMessage = when (primaryResult) {
            is ResolveOutcome.Resolved -> "No genuine audio-only stream was returned."
            is ResolveOutcome.Failed -> primaryResult.message
        }
        val fallbackMessage = when (fallbackResult) {
            is ResolveOutcome.Resolved -> "No genuine audio-only stream was returned."
            is ResolveOutcome.Failed -> fallbackResult.message
        }
        ResolveOutcome.Failed(
            "Audio-only resolution failed. ${primary.id}: $primaryMessage ${secondary.id}: $fallbackMessage",
            (fallbackResult as? ResolveOutcome.Failed)?.retryable ?: false
        )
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
        if (YouTubeAccessFailurePolicy.isAuthenticationGate(message)) return false
        // 403/429 are access/rate-limit responses, not transient socket failures.
        // Calling a second extractor immediately often doubles pressure on the
        // same network identity, so surface the failure and let the cooldown expire.
        if (listOf("http 403", "http 429", "status code 403", "status code 429",
                "too many requests", "rate limit", "forbidden").any(message::contains)) return false
        if (listOf("private video", "video unavailable", "has been removed", "age-restricted", "members-only")
                .any(message::contains)) return false
        return error is IOException || listOf(
            "timeout", "temporarily unavailable", "connection reset", "connection refused",
            "sign in to confirm", "not a bot", "bot", "extract", "parsing", "unsupported"
        ).any(message::contains)
    }
}

/**
 * yt-dlp Android adapter. Reflection isolates the app from wrapper API changes
 * while using its documented getInfo(YoutubeDLRequest) path. It does not add
 * cookies, spoof identity, or attempt to bypass access restrictions.
 */
class YtDlpFallbackProvider(private val context: Context) : ExtractionProvider {
    override val id: String = "yt-dlp"

    override suspend fun resolve(url: String): ResolveOutcome = withContext(Dispatchers.IO) {
        try {
            YouTubeUrlValidator.requireValid(url)
            val root = Class.forName("com.yausername.youtubedl_android.YoutubeDL")
            val singleton = root.getMethod("getInstance").invoke(null)
            val init = root.methods.firstOrNull {
                it.name == "init" && it.parameterTypes.size == 1 &&
                    it.parameterTypes[0].isAssignableFrom(context.applicationContext.javaClass)
            } ?: throw IllegalStateException("yt-dlp Android runtime has no supported init(Context) method")
            init.invoke(singleton, context.applicationContext)

            val requestClass = Class.forName("com.yausername.youtubedl_android.YoutubeDLRequest")
            val request = requestClass.getConstructor(String::class.java).newInstance(url)
            val addOption = requestClass.getMethod("addOption", String::class.java)
            listOf("--no-warnings", "--no-playlist").forEach { addOption.invoke(request, it) }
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
                val mediaUrl = string(item, "Url")?.takeIf { it.startsWith("http") } ?: return@mapNotNull null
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
            if (streams.isEmpty()) return@withContext ResolveOutcome.Failed("yt-dlp returned no compatible direct media formats.", false)

            val uploadDate = string(info, "UploadDate")?.let { date ->
                runCatching { java.time.LocalDate.parse(date, java.time.format.DateTimeFormatter.BASIC_ISO_DATE)
                    .atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli() }.getOrNull()
            }
            val video = Video(
                id = string(info, "Id") ?: url,
                title = string(info, "Title") ?: "Untitled video",
                channelId = string(info, "ChannelId") ?: string(info, "UploaderId"),
                channelName = string(info, "Channel") ?: string(info, "Uploader"),
                thumbnailUrl = string(info, "Thumbnail")?.takeIf { it.startsWith("http") },
                durationSeconds = number(info, "Duration").takeIf { it > 0L },
                publishedAtEpochMs = uploadDate,
                viewCount = number(info, "ViewCount").takeIf { it > 0L },
                url = string(info, "WebpageUrl")?.takeIf { it.startsWith("http") } ?: url
            )
            ResolveOutcome.Resolved(video, streams, id)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            val rootCause = error.cause ?: error
            ResolveOutcome.Failed("yt-dlp fallback: ${rootCause.message ?: rootCause.javaClass.simpleName}", false)
        }
    }
}
