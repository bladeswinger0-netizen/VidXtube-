package app.vidxtube.core.network

import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * LyricsPlus V2 adapter.
 *
 * The service aggregates external lyrics catalogues and normalizes their
 * timelines. This adapter consumes only its public read endpoint; it does not
 * submit user content, use account cookies, or perform source scraping itself.
 */
internal class LyricsPlusProvider(
    private val client: OkHttpClient
) {
    fun findLyrics(title: String, artist: String, durationMs: Long?): LyricsDocument? {
        val hosts = listOf(
            "https://lyricsplus.prjktla.my.id",
            "https://lyricsplus.prjktla.workers.dev",
            "https://lyricsplus-seven.vercel.app"
        )
        for (host in hosts) {
            val url = runCatching {
                "$host/v2/lyrics/get".toHttpUrl().newBuilder()
                    .addQueryParameter("title", title)
                    .addQueryParameter("artist", artist)
                    .apply {
                        durationMs?.takeIf { it > 0L }?.let {
                            addQueryParameter("duration", "%.3f".format(java.util.Locale.US, it / 1_000.0))
                        }
                    }
                    .addQueryParameter(
                        "source",
                        "apple,lyricsplus,musixmatch,spotify,qq,deezer,musixmatch-word"
                    )
                    .build()
            }.getOrNull() ?: continue
            val body = requestText(url) ?: continue
            val parsed = parsePayload(body, title, artist, durationMs)
            if (parsed != null) return parsed
        }
        return null
    }

    private fun requestText(url: okhttp3.HttpUrl): String? {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "Swarlyx/1.1 (Android lyrics lookup)")
            .get()
            .build()
        return try {
            client.newCall(request).apply {
                timeout().timeout(6, TimeUnit.SECONDS)
            }.execute().use { response ->
                if (!response.isSuccessful) null
                else response.body?.string()?.takeIf(String::isNotBlank)
            }
        } catch (_: IOException) {
            null
        }
    }

    companion object {
        const val PROVIDER_NAME = "LyricsPlus"
        const val CACHE_PREFIX = "LYRICSPLUS_V2:"

        internal fun parsePayload(
            body: String,
            requestedTitle: String,
            requestedArtist: String,
            requestedDurationMs: Long?
        ): LyricsDocument? {
            val root = runCatching { JSONObject(body) }.getOrNull() ?: return null
            val metadata = root.optJSONObject("metadata")
                ?: root.optJSONObject("selectedSongMetadata")
                ?: root.optJSONObject("processingTime")?.optJSONObject("selectedSongMetadata")
                ?: return null
            val title = metadata.optString("title").trim()
            val artist = metadata.optString("artist").trim()
            val duration = metadata.optDouble("totalDuration", Double.NaN)
                .takeIf { it.isFinite() && it > 0.0 }
                ?.let { (it * 1_000.0).toLong() }
                ?: metadata.optLong("durationMs", 0L).takeIf { it > 0L }
            if (!LyricsMatchPolicy.accepts(
                    requestedTitle, requestedArtist, requestedDurationMs,
                    title, artist, duration
                )) return null

            val entries = root.optJSONArray("lyrics") ?: return null
            val parsed = (0 until entries.length()).mapNotNull { index ->
                val entry = entries.optJSONObject(index) ?: return@mapNotNull null
                val wordEntries = entry.optJSONArray("syllabus") ?: JSONArray()
                val words = (0 until wordEntries.length()).mapNotNull { wordIndex ->
                    val word = wordEntries.optJSONObject(wordIndex) ?: return@mapNotNull null
                    val text = word.optString("text").takeIf(String::isNotBlank) ?: return@mapNotNull null
                    val start = numericLong(word, "time") ?: return@mapNotNull null
                    val durationMs = numericLong(word, "duration")?.coerceAtLeast(0L)
                    LyricWord(start, start + (durationMs ?: 0L), text)
                }
                val lineText = entry.optString("text").trim().ifBlank {
                    words.joinToString("") { it.text }.trim()
                }
                if (lineText.isBlank()) return@mapNotNull null
                val time = numericLong(entry, "time")?.takeIf { it >= 0L }
                LyricLine(time, lineText, words)
            }.sortedBy { it.timestampMs ?: Long.MAX_VALUE }

            if (parsed.isEmpty()) return null
            val type = root.optString("type")
            val synced = (type.equals("Line", true) || type.equals("Word", true)) &&
                parsed.any { it.timestampMs != null }
            val normalizedLines = parsed.mapIndexed { index, line ->
                if (line.words.isEmpty()) line else {
                    val words = line.words.mapIndexed { wordIndex, word ->
                        val nextStart = line.words.getOrNull(wordIndex + 1)?.startTimeMs
                        val fallbackEnd = nextStart ?: (word.startTimeMs + 500L)
                        word.copy(endTimeMs = maxOf(word.startTimeMs, word.endTimeMs.takeIf { it > word.startTimeMs } ?: fallbackEnd))
                    }
                    line.copy(words = words)
                }
            }
            return LyricsDocument(
                trackName = title,
                artistName = artist,
                lines = normalizedLines,
                isSynced = synced,
                provider = PROVIDER_NAME,
                rawLyrics = CACHE_PREFIX + body
            )
        }

        private fun numericLong(json: JSONObject, key: String): Long? =
            when (val value = json.opt(key)) {
                is Number -> value.toLong()
                is String -> value.toDoubleOrNull()?.takeIf { it.isFinite() }?.toLong()
                else -> null
            }
    }
}
