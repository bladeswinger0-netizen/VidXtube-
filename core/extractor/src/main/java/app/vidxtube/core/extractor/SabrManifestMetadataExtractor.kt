package app.vidxtube.core.extractor

import app.vidxtube.core.model.SabrPlaybackFormat
import app.vidxtube.core.model.SabrPlaybackMetadata
import app.vidxtube.core.network.HttpClientProvider
import app.vidxtube.core.network.HttpRequestHeaderPolicy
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
                val descriptor = SabrManifestParser.parse(output.toString(Charsets.UTF_8.name()))
                val endpoint = descriptor.endpointForTransport() ?: return null
                val formats = descriptor.formats.mapNotNull { format ->
                    val itag = format.formatId.itag ?: return@mapNotNull null
                    SabrPlaybackFormat(
                        itag = itag,
                        mimeType = format.mimeType,
                        codecs = format.codecs,
                        width = format.width,
                        height = format.height,
                        bitrate = format.bitrate,
                        audioTrackId = format.audioTrackId,
                        language = format.language,
                        isDrc = format.isDrc
                    )
                }
                if (formats.isEmpty()) return null
                SabrPlaybackMetadata(
                    endpoint = endpoint,
                    encodedStreamerConfig = descriptor.ustreamerConfigForRequest(),
                    formats = formats,
                    requiresProofOfOriginToken = descriptor.hasProofOfOriginToken
                )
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
