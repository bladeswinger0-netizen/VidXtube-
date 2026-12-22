package app.vidxtube.core.extractor

import app.vidxtube.core.model.CaptionTrack
import app.vidxtube.core.network.HttpClientProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.ByteArrayOutputStream

class CaptionTranscriptRepository {
    suspend fun load(track: CaptionTrack): Result<String> = withContext(Dispatchers.IO) {
        try {
            require(track.mimeType in SUPPORTED_MIME_TYPES) { "Unsupported caption format" }
            val url = java.net.URI(track.url)
            require(url.scheme in setOf("https", "http") && !url.host.isNullOrBlank()) {
                "Caption URL must use HTTP or HTTPS"
            }
            val request = Request.Builder().url(track.url)
                .header("User-Agent", "VidxSrot/1.0.0 (Android)")
                .header("Accept", "text/vtt, application/x-subrip, application/ttml+xml, text/plain")
                .build()
            val text = HttpClientProvider.client.newCall(request).execute().use { response ->
                check(response.isSuccessful) { "Caption request failed (HTTP ${response.code})" }
                val body = response.body ?: error("Caption response was empty")
                require(body.contentLength() <= MAX_BYTES || body.contentLength() == -1L) {
                    "Caption file is too large"
                }
                body.byteStream().use { input ->
                    val output = ByteArrayOutputStream()
                    val buffer = ByteArray(8 * 1024)
                    var total = 0
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        total += read
                        require(total <= MAX_BYTES) { "Caption file is too large" }
                        output.write(buffer, 0, read)
                    }
                    output.toString(Charsets.UTF_8.name())
                }
            }
            Result.success(parseCaptionTranscript(text, track.mimeType))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    companion object {
        private const val MAX_BYTES = 3 * 1024 * 1024
        private val SUPPORTED_MIME_TYPES = setOf(
            "text/vtt", "application/x-subrip", "application/ttml+xml"
        )
    }
}

internal fun parseCaptionTranscript(raw: String, mimeType: String): String {
    require(mimeType in setOf("text/vtt", "application/x-subrip", "application/ttml+xml"))
    val normalized = raw
        .replace("\r\n", "\n")
        .replace('\r', '\n')
    val withoutHeaders = if (mimeType == "application/ttml+xml") {
        normalized.replace(Regex("(?i)</p\\s*>"), "\n")
            .replace(Regex("(?is)<(head|styling|layout)[^>]*>.*?</\\1>"), "")
            .replace(Regex("(?is)<[^>]+>"), " ")
    } else {
        normalized.lines().let { lines ->
            lines.filterIndexed { index, line ->
                val trimmed = line.trim()
                val isTimestamp = trimmed.matches(Regex("\\d{1,2}:\\d{2}(?::\\d{2})?[.,]\\d{3}\\s+-->.*"))
                val isCueNumber = trimmed.matches(Regex("\\d+")) &&
                    lines.getOrNull(index + 1)?.trim()?.matches(
                        Regex("\\d{1,2}:\\d{2}(?::\\d{2})?[.,]\\d{3}\\s+-->.*")
                    ) == true
                !(
                    trimmed.equals("WEBVTT", ignoreCase = true) ||
                        trimmed.startsWith("NOTE", ignoreCase = true) ||
                        trimmed.startsWith("STYLE", ignoreCase = true) ||
                        trimmed.startsWith("REGION", ignoreCase = true) ||
                        isTimestamp || isCueNumber
                    )
            }.joinToString("\n")
        }
    }
    return withoutHeaders
        .replace(Regex("<[^>]+>"), "")
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&nbsp;", " ")
        .lineSequence()
        .map { it.replace(Regex("\\s+"), " ").trim() }
        .filter { it.isNotBlank() }
        .distinctConsecutive()
        .joinToString("\n")
        .trim()
}

private fun Sequence<String>.distinctConsecutive(): Sequence<String> = sequence {
    var previous: String? = null
    for (line in this@distinctConsecutive) {
        if (line != previous) yield(line)
        previous = line
    }
}
