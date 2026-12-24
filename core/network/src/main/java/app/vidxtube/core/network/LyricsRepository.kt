package app.vidxtube.core.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class LyricLine(
    val timestampMs: Long?,
    val text: String
)

data class LyricsDocument(
    val trackName: String,
    val artistName: String,
    val lines: List<LyricLine>,
    val isSynced: Boolean,
    val provider: String = "LRCLIB"
)

/**
 * User-initiated lyrics lookup. Only the track and artist query are sent to
 * LRCLIB; no account identifier, playback history or listening telemetry is sent.
 */
class LyricsRepository(
    private val client: OkHttpClient = defaultClient()
) {
    suspend fun findLyrics(
        trackName: String,
        artistName: String?,
        durationMs: Long?
    ): LyricsDocument? = withContext(Dispatchers.IO) {
        val title = trackName.trim().takeIf(String::isNotEmpty) ?: return@withContext null
        val artist = artistName?.trim()?.takeIf(String::isNotEmpty) ?: return@withContext null
        val url = "https://lrclib.net/api/get".toHttpUrl().newBuilder()
            .addQueryParameter("track_name", title)
            .addQueryParameter("artist_name", artist)
            .apply {
                durationMs?.takeIf { it > 0L }?.let {
                    addQueryParameter("duration", ((it + 500L) / 1_000L).toString())
                }
            }
            .build()
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "VidxSrot-Peak/1.0 (Android lyrics lookup)")
            .get()
            .build()
        runCatching {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                val body = response.body?.string()?.takeIf(String::isNotBlank)
                    ?: return@withContext null
                val json = JSONObject(body)
                val synced = json.optString("syncedLyrics").takeIf(String::isNotBlank)
                val plain = json.optString("plainLyrics").takeIf(String::isNotBlank)
                val lines = synced?.let(::parseLrcLines)
                    ?.takeIf { it.isNotEmpty() }
                    ?: plain?.lineSequence()
                        ?.map(String::trim)
                        ?.filter(String::isNotEmpty)
                        ?.map { LyricLine(null, it) }
                        ?.toList()
                    ?: return@withContext null
                LyricsDocument(
                    trackName = json.optString("trackName").ifBlank { title },
                    artistName = json.optString("artistName").ifBlank { artist },
                    lines = lines,
                    isSynced = synced != null && lines.any { it.timestampMs != null }
                )
            }
        }.getOrNull()
    }

    companion object {
        private val TIMESTAMP = Regex("""\[(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?]""")

        internal fun parseLrcLines(source: String): List<LyricLine> =
            source.lineSequence().flatMap { line ->
                val matches = TIMESTAMP.findAll(line).toList()
                if (matches.isEmpty()) {
                    val text = line.trim()
                    if (text.isEmpty()) emptySequence()
                    else sequenceOf(LyricLine(null, text))
                } else {
                    val text = TIMESTAMP.replace(line, "").trim()
                    val validMatches = matches.filter { match ->
                        match.groupValues[2].toLongOrNull()?.let { it in 0L..59L } == true
                    }
                    if (text.isEmpty()) emptySequence()
                    else if (validMatches.isEmpty()) sequenceOf(LyricLine(null, text))
                    else validMatches.asSequence().map { match ->
                        val minutes = match.groupValues[1].toLong()
                        val seconds = match.groupValues[2].toLong()
                        val fractionText = match.groupValues[3]
                        val fractionMs = when (fractionText.length) {
                            1 -> fractionText.toLong() * 100L
                            2 -> fractionText.toLong() * 10L
                            3 -> fractionText.toLong()
                            else -> 0L
                        }
                        LyricLine((minutes * 60L + seconds) * 1_000L + fractionMs, text)
                    }
                }
            }.sortedBy { it.timestampMs ?: Long.MAX_VALUE }.toList()

        private fun defaultClient() = OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .callTimeout(15, TimeUnit.SECONDS)
            .build()
    }
}
