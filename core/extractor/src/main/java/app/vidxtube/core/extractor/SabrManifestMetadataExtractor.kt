package app.vidxtube.core.extractor

import app.vidxtube.core.model.SabrPlaybackByteRange
import app.vidxtube.core.model.SabrPlaybackFormat
import app.vidxtube.core.model.SabrPlaybackMetadata
import app.vidxtube.core.network.HttpClientProvider
import app.vidxtube.core.network.HttpRequestHeaderPolicy
import app.vidxtube.core.sabr.manifest.SabrManifestDescriptor
import app.vidxtube.core.sabr.manifest.SabrManifestFormat
import app.vidxtube.core.sabr.manifest.SabrManifestParser
import java.io.ByteArrayOutputStream
import java.net.URI
import java.util.Locale
import okhttp3.Request

/**
 * Best-effort SABR metadata discovery from the DASH MPD returned by the
 * configured extractor. Ordinary DASH/HLS playback remains independent:
 * absent or unsupported SABR metadata simply returns null.
 */
internal class SabrManifestMetadataExtractor {
    fun extract(mpdUrl: String?): SabrPlaybackMetadata? {
        val url = mpdUrl?.takeIf(::isTrustedManifestUrl) ?: return null
        return runCatching {
            val request = Request.Builder().url(url).get().apply {
                HttpRequestHeaderPolicy.withYouTubeDefaults(emptyMap()).forEach { (name, value) ->
                    header(name, value)
                }
                header("Accept", "application/dash+xml, application/xml;q=0.9, */*;q=0.1")
            }.build()
            HttpClientProvider.client.newBuilder()
                .followRedirects(false)
                .followSslRedirects(false)
                .build()
                .newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val body = response.body ?: return null
                val declared = body.contentLength()
                require(declared < 0L || declared <= MAX_MPD_BYTES) { "DASH manifest exceeds size limit" }
                val output = ByteArrayOutputStream()
                body.byteStream().use { input ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        require(output.size().toLong() + read <= MAX_MPD_BYTES) {
                            "DASH manifest exceeds size limit"
                        }
                        output.write(buffer, 0, read)
                    }
                }
                SabrManifestParser.parse(output.toString(Charsets.UTF_8.name())).toPlaybackMetadata()
            }
        }.getOrNull()
    }

    internal fun isTrustedManifestUrl(value: String): Boolean = runCatching {
        val uri = URI(value)
        val host = uri.host?.lowercase(Locale.ROOT) ?: return@runCatching false
        val trustedHost = host == "googlevideo.com" || host.endsWith(".googlevideo.com")
        uri.scheme.equals("https", true) && trustedHost &&
            (uri.port == -1 || uri.port == 443) &&
            uri.rawUserInfo == null && uri.rawFragment == null
    }.getOrDefault(false)

    companion object {
        private const val MAX_MPD_BYTES = 2 * 1024 * 1024
    }
}

/** Preserve the format inventory needed by a future DASH-style SABR MediaSource. */
internal fun SabrManifestDescriptor.toPlaybackMetadata(): SabrPlaybackMetadata? {
    val endpoint = endpointForTransport() ?: return null
    val playbackFormats = formats.mapNotNull(SabrManifestFormat::toPlaybackFormat)
    if (playbackFormats.isEmpty()) return null
    return SabrPlaybackMetadata(
        endpoint = endpoint,
        encodedStreamerConfig = ustreamerConfigForRequest(),
        formats = playbackFormats,
        requiresProofOfOriginToken = hasProofOfOriginToken,
        durationMs = durationMs,
        isDynamic = isDynamic
    )
}

internal fun SabrManifestFormat.toPlaybackFormat(): SabrPlaybackFormat? {
    val itag = formatId.itag?.takeIf { it > 0 } ?: return null
    fun range(start: Long?, end: Long?): SabrPlaybackByteRange? {
        if (start == null || end == null || start < 0L || end < start) return null
        return SabrPlaybackByteRange(start, end)
    }
    return SabrPlaybackFormat(
        itag = itag,
        mimeType = mimeType,
        codecs = codecs,
        width = width,
        height = height,
        bitrate = bitrate,
        audioTrackId = audioTrackId,
        language = language,
        isDrc = isDrc,
        quality = quality,
        qualityLabel = qualityLabel,
        durationMs = durationMs,
        audioChannels = audioChannels,
        sampleRate = sampleRate,
        lastModified = formatId.lastModified,
        xtags = formatId.xtags,
        initializationRange = range(initRangeStart, initRangeEnd),
        indexRange = range(indexRangeStart, indexRangeEnd)
    )
}
