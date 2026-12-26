package app.vidxtube.core.network

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.long
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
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

        private val json = Json { ignoreUnknownKeys = true }

        internal fun parsePayload(
            body: String,
            requestedTitle: String,
            requestedArtist: String,
            requestedDurationMs: Long?
        ): LyricsDocument? {
            val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
                ?: return null
            val metadata = root.objectAt("metadata")
                ?: root.objectAt("selectedSongMetadata")
                ?: root.objectAt("processingTime")?.objectAt("selectedSongMetadata")
                ?: return null
            val title = metadata.stringAt("title").trim()
            val artist = metadata.stringAt("artist").trim()
            val duration = metadata.numberAt("totalDuration")
                ?.takeIf { it > 0.0 }
                ?.let { (it * 1_000.0).toLong() }
                ?: metadata.longAt("durationMs")?.takeIf { it > 0L }
            if (!LyricsMatchPolicy.accepts(
                    requestedTitle, requestedArtist, requestedDurationMs,
                    title, artist, duration
                )) return null

            val durationLimit = requestedDurationMs?.takeIf { it >= 0L }?.let {
                if (it > Long.MAX_VALUE - 15_000L) Long.MAX_VALUE else it + 15_000L
            }
            val entries = root.arrayAt("lyrics") ?: return null
            val parsed = entries.mapNotNull { element ->
                val entry = element.objectOrNull() ?: return@mapNotNull null
                val words = entry.arrayAt("syllabus").orEmpty().mapNotNull { wordElement ->
                    val word = wordElement.objectOrNull() ?: return@mapNotNull null
                    val text = word.stringAt("text").takeIf(String::isNotBlank)
                        ?: return@mapNotNull null
                    val start = word.longAt("time")?.takeIf { it >= 0L }
                        ?: return@mapNotNull null
                    val wordDuration = word.longAt("duration")?.takeIf { it > 0L }
                    if (durationLimit != null && start > durationLimit) return@mapNotNull null
                    val end = wordDuration?.let {
                        if (start > Long.MAX_VALUE - it) Long.MAX_VALUE else start + it
                    } ?: start
                    val boundedEnd = if (durationLimit == null) end else minOf(end, durationLimit)
                    LyricWord(start, boundedEnd, text)
                }.sortedBy { it.startTimeMs }
                val lineText = entry.stringAt("text").trim().ifBlank {
                    words.joinToString("") { it.text }.trim()
                }
                if (lineText.isBlank()) return@mapNotNull null
                // Some word-level responses omit the parent line timestamp.
                // The first valid word is a real timestamp, not an estimate.
                val time = entry.longAt("time")?.takeIf {
                    it >= 0L && (durationLimit == null || it <= durationLimit)
                } ?: words.firstOrNull()?.startTimeMs
                LyricLine(time, lineText, words)
            }.sortedBy { it.timestampMs ?: Long.MAX_VALUE }

            if (parsed.isEmpty()) return null
            val type = root.stringAt("type")
            val synced = (type.equals("Line", true) || type.equals("Word", true)) &&
                parsed.any { line -> line.timestampMs != null || line.words.any { it.startTimeMs >= 0L } }
            val normalizedLines = parsed.map { line ->
                if (line.words.isEmpty()) line else {
                    val words = line.words.mapIndexedNotNull { wordIndex, word ->
                        val nextStart = line.words.getOrNull(wordIndex + 1)?.startTimeMs
                        val fallbackEnd = nextStart ?: if (word.startTimeMs <= Long.MAX_VALUE - 500L) {
                            word.startTimeMs + 500L
                        } else Long.MAX_VALUE
                        val candidateEnd =
                            word.endTimeMs.takeIf { it > word.startTimeMs } ?: fallbackEnd
                        val boundedEnd = durationLimit?.let { minOf(candidateEnd, it) } ?: candidateEnd
                        if (boundedEnd <= word.startTimeMs) null
                        else word.copy(endTimeMs = boundedEnd)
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

        private fun JsonObject.objectAt(key: String): JsonObject? =
            this[key]?.objectOrNull()

        private fun JsonObject.arrayAt(key: String): JsonArray? =
            runCatching { this[key]?.jsonArray }.getOrNull()

        private fun JsonObject.stringAt(key: String): String =
            this[key]?.jsonPrimitive?.contentOrNull.orEmpty()

        private fun JsonObject.longAt(key: String): Long? =
            this[key]?.jsonPrimitive?.longOrNull
                ?: this[key]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull()
                    ?.takeIf { it.isFinite() }?.toLong()

        private fun JsonObject.numberAt(key: String): Double? =
            this[key]?.jsonPrimitive?.doubleOrNull
                ?: this[key]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull()
                    ?.takeIf { it.isFinite() }

        private fun JsonElement.objectOrNull(): JsonObject? =
            runCatching { jsonObject }.getOrNull()
    }
}
