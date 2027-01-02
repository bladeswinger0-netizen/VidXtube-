package app.vidxtube.core.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class LyricWord(
    val startTimeMs: Long,
    val endTimeMs: Long,
    val text: String
)

data class LyricLine(
    val timestampMs: Long?,
    val text: String,
    val words: List<LyricWord> = emptyList()
)

data class LyricsDocument(
    val trackName: String,
    val artistName: String,
    val lines: List<LyricLine>,
    val isSynced: Boolean,
    val provider: String = "LRCLIB",
    val rawLyrics: String? = null,
    val submitterName: String? = null,
    val submitterKeyId: String? = null
)

/**
 * Lyrics lookup is metadata-only: it sends the current track title, artist and
 * duration, never an account identifier, playback history or listening telemetry.
 *
 * Source quality is ranked word-synced > line-synced > plain text. A plain
 * LRCLIB exact/search match is retained as a fallback while richer sources are
 * checked, rather than short-circuiting before LyricsPlus can return a timeline.
 */
class LyricsRepository(
    private val client: OkHttpClient = defaultClient(),
    aggregatorBaseUrl: String = ""
) {
    private val cache = ConcurrentHashMap<String, LyricsDocument>()
    private val lyricsPlus = LyricsPlusProvider(client)
    private val betterLyrics = BetterLyricsProvider(client)
    private val pythonEngine = SwarlyxLyricsEngineProvider(aggregatorBaseUrl, client)

    suspend fun findLyrics(
        trackName: String,
        artistName: String?,
        durationMs: Long?,
        albumName: String? = null,
        videoId: String? = null
    ): LyricsDocument? = withContext(Dispatchers.IO) {
        val title = trackName.trim().takeIf(String::isNotEmpty) ?: return@withContext null
        val artist = artistName?.trim()?.takeIf(String::isNotEmpty)
        val duration = durationMs?.takeIf { it > 0L }
        val cacheKey = listOf(
            normalize(title), normalize(artist.orEmpty()), duration?.toString().orEmpty(),
            normalize(albumName.orEmpty()), videoId.orEmpty()
        ).joinToString("|")
        cache[cacheKey]?.let { return@withContext it }

        val exactUrl = "https://lrclib.net/api/get".toHttpUrl().newBuilder()
            .addQueryParameter("track_name", title)
            .apply { artist?.let { addQueryParameter("artist_name", it) } }
            .apply { duration?.let { addQueryParameter("duration", ((it + 500L) / 1_000L).toString()) } }
            .build()
        val exact = requestText(exactUrl)?.let { body ->
            runCatching { JSONObject(body) }.getOrNull()?.let { candidate ->
                if (LyricsMatchPolicy.accepts(
                        requestedTitle = title,
                        requestedArtist = artist,
                        requestedDurationMs = duration,
                        candidateTitle = candidate.optString("trackName"),
                        candidateArtist = candidate.optString("artistName"),
                        candidateDurationMs = candidate.optDouble("duration", Double.NaN)
                            .takeIf { it.isFinite() && it > 0.0 }?.let { (it * 1_000.0).toLong() }
                    )) parseLrclibDocument(candidate, title, artist.orEmpty()) else null
            }
        }

        val searchQuery = listOfNotNull(title, artist).joinToString(" ")
        val searchUrl = "https://lrclib.net/api/search".toHttpUrl().newBuilder()
            .addQueryParameter("q", searchQuery)
            .build()
        val searched = requestText(searchUrl)?.let { body ->
            runCatching {
                chooseSearchMatch(JSONArray(body), title, artist, duration)
            }.getOrNull()
        }

        // Try the richer aggregator even when LRCLIB has only line timing or
        // plain text. The selection policy below keeps the strongest match.
        val aggregated = artist?.let { lyricsPlus.findLyrics(title, it, duration) }
        val better = artist?.let { betterLyrics.findLyrics(title, it, albumName, duration, videoId) }
        val nativeBest = LyricsSelectionPolicy.best(
            LyricsSelectionPolicy.constrainToDuration(exact, duration),
            LyricsSelectionPolicy.constrainToDuration(searched, duration),
            LyricsSelectionPolicy.constrainToDuration(better, duration),
            LyricsSelectionPolicy.constrainToDuration(aggregated, duration)
        )
        // Skip the fallback only when native lyrics contain a genuinely valid
        // word timeline. A malformed/non-positive/overlapping cue list must not
        // suppress another provider that may return usable karaoke timings.
        val python = if (nativeBest?.let(LyricsSelectionPolicy::hasValidWordTiming) == true) null
            else artist?.let { pythonEngine.findLyrics(title, it, albumName, duration, videoId) }
        val best = LyricsSelectionPolicy.best(
            nativeBest,
            LyricsSelectionPolicy.constrainToDuration(python, duration)
        )
        if (best?.isSynced == true) {
            cache[cacheKey] = best
            return@withContext best
        }

        // Keep the best metadata-matched plain result before using a looser
        // plain-text endpoint, which has no duration or recording identity.
        val plain = best ?: artist?.let { findPlainLyrics(it, title) }
        if (plain != null) cache[cacheKey] = plain
        plain
    }

    private fun chooseSearchMatch(
        results: JSONArray,
        requestedTitle: String,
        requestedArtist: String?,
        requestedDurationMs: Long?
    ): LyricsDocument? {
        val candidates = (0 until results.length()).mapNotNull { index ->
            val item = results.optJSONObject(index) ?: return@mapNotNull null
            val candidateTitle = item.optString("trackName").trim()
            val candidateArtist = item.optString("artistName").trim()
            val candidateDuration = item.optDouble("duration", Double.NaN)
                .takeIf { it.isFinite() && it > 0.0 }
                ?.let { (it * 1_000.0).toLong() }
            if (!LyricsMatchPolicy.accepts(
                    requestedTitle, requestedArtist, requestedDurationMs,
                    candidateTitle, candidateArtist, candidateDuration
                )) return@mapNotNull null
            item
        }
        val best = candidates.sortedWith(
            compareBy<JSONObject> {
                val synced = it.optString("syncedLyrics")
                when {
                    WORD_TIMESTAMP.containsMatchIn(synced) -> 0
                    synced.isNotBlank() -> 1
                    else -> 2
                }
            }.thenBy {
                val seconds = it.optDouble("duration", Double.NaN)
                if (requestedDurationMs != null && seconds.isFinite() && seconds > 0.0)
                    kotlin.math.abs((seconds * 1_000.0).toLong() - requestedDurationMs)
                else Long.MAX_VALUE
            }
        ).firstOrNull {
            it.optString("syncedLyrics").isNotBlank() || it.optString("plainLyrics").isNotBlank()
        } ?: return null
        return parseLrclibDocument(best, requestedTitle, requestedArtist.orEmpty())
    }

    private fun findPlainLyrics(artist: String, title: String): LyricsDocument? {
        val url = "https://api.lyrics.ovh/v1".toHttpUrl().newBuilder()
            .addPathSegment(artist)
            .addPathSegment(title)
            .build()
        val body = requestText(url) ?: return null
        val lyrics = runCatching { JSONObject(body).optString("lyrics").trim() }.getOrNull()
            ?.takeIf(String::isNotBlank) ?: return null
        return LyricsDocument(
            trackName = title,
            artistName = artist,
            lines = parsePlainLines(lyrics),
            isSynced = false,
            provider = "Lyrics.ovh",
            rawLyrics = lyrics
        )
    }

    private fun requestText(url: HttpUrl): String? {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "Swarlyx/1.1 (Android lyrics lookup)")
            .get()
            .build()
        return try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) null
                else response.body?.string()?.takeIf(String::isNotBlank)
            }
        } catch (_: java.io.IOException) {
            null
        }
    }

    /** Rehydrates provider text from Room without requiring a network request. */
    fun parseCachedLyrics(
        trackName: String,
        artistName: String,
        rawLyrics: String,
        provider: String,
        isSynced: Boolean,
        durationMs: Long? = null
    ): LyricsDocument? {
        val text = rawLyrics.trim().takeIf(String::isNotEmpty) ?: return null
        val parsed = if (provider == LyricsPlusProvider.PROVIDER_NAME) {
            LyricsPlusProvider.parsePayload(
                text.removePrefix(LyricsPlusProvider.CACHE_PREFIX), trackName, artistName, durationMs
            )
        } else if (provider.startsWith(BetterLyricsProvider.PROVIDER_NAME)) {
            val cached = text.removePrefix(BetterLyricsProvider.CACHE_PREFIX)
            val endpoint = cached.substringBefore('\n')
            val body = cached.substringAfter('\n', "")
            BetterLyricsProvider.parsePayload(
                body, endpoint, trackName, artistName,
                durationMs ?: (Long.MAX_VALUE - 15_000L), "cached"
            )
        } else {
            val lines = if (isSynced) parseLrcLines(text) else parsePlainLines(text)
            if (lines.isEmpty()) null else LyricsDocument(
                trackName = trackName,
                artistName = artistName,
                lines = lines,
                isSynced = isSynced && lines.any { it.timestampMs != null },
                provider = provider,
                rawLyrics = text
            )
        }
        return LyricsSelectionPolicy.constrainToDuration(parsed, durationMs)
    }
    }

    private fun parseLrclibDocument(
        json: JSONObject,
        fallbackTitle: String,
        fallbackArtist: String
    ): LyricsDocument? {
        val synced = json.optString("syncedLyrics").takeIf(String::isNotBlank)
        val plain = json.optString("plainLyrics").takeIf(String::isNotBlank)
        val lines = synced?.let(::parseLrcLines)?.takeIf { it.isNotEmpty() }
            ?: plain?.let(::parsePlainLines)?.takeIf { it.isNotEmpty() }
            ?: return null
        return LyricsDocument(
            trackName = json.optString("trackName").ifBlank { fallbackTitle },
            artistName = json.optString("artistName").ifBlank { fallbackArtist },
            lines = lines,
            isSynced = synced != null && lines.any { it.timestampMs != null },
            provider = "LRCLIB",
            rawLyrics = synced ?: plain
        )
    }

    companion object {
        private val TIMESTAMP = Regex("""\[(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?]""")
        private val WORD_TIMESTAMP = Regex("""<(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?>""")

        private fun normalize(value: String): String =
            value.lowercase().replace(Regex("""[^\p{L}\p{N}]+"""), " ").trim()
                .replace(Regex("""\s+"""), " ")

        private fun isValidTimestamp(match: MatchResult): Boolean =
            match.groupValues[2].toLongOrNull()?.let { it in 0L..59L } == true

        private fun timestampToMillis(groups: List<String>): Long {
            val minutes = groups[1].toLong()
            val seconds = groups[2].toLong()
            val fractionText = groups[3]
            val fractionMs = when (fractionText.length) {
                1 -> fractionText.toLong() * 100L
                2 -> fractionText.toLong() * 10L
                3 -> fractionText.toLong()
                else -> 0L
            }
            return (minutes * 60L + seconds) * 1_000L + fractionMs
        }

        internal fun parsePlainLines(source: String): List<LyricLine> =
            source.lineSequence().map(String::trim).filter(String::isNotEmpty)
                .map { LyricLine(null, it) }.toList()

        internal fun parseLrcLines(source: String): List<LyricLine> =
            source.lineSequence().flatMap { line ->
                val matches = TIMESTAMP.findAll(line).toList()
                if (matches.isEmpty()) {
                    // Enhanced LRC may contain only word-level <mm:ss.xx> cues,
                    // without a leading [mm:ss.xx] line timestamp.
                    val wordMatches = WORD_TIMESTAMP.findAll(line).toList()
                    if (wordMatches.isNotEmpty()) {
                        val words = wordMatches.mapIndexedNotNull { index, match ->
                            val start = timestampToMillis(match.groupValues)
                            val next = wordMatches.getOrNull(index + 1)?.let {
                                timestampToMillis(it.groupValues)
                            }
                            val textStart = match.range.last + 1
                            val textEnd = wordMatches.getOrNull(index + 1)?.range?.first ?: line.length
                            val wordText = line.substring(textStart, textEnd)
                            if (wordText.isBlank()) null
                            else LyricWord(start, (next ?: (start + 500L)).coerceAtLeast(start + 1L), wordText)
                        }
                        val text = WORD_TIMESTAMP.replace(line, "").trim()
                        if (text.isBlank()) emptySequence()
                        else sequenceOf(LyricLine(words.firstOrNull()?.startTimeMs, text, words))
                    } else {
                        val text = line.trim()
                        if (text.isEmpty()) emptySequence()
                        else sequenceOf(LyricLine(null, text))
                    }
                } else {
                    val body = TIMESTAMP.replace(line, "").trim()
                    val validMatches = matches.filter(::isValidTimestamp)
                    val wordMatches = WORD_TIMESTAMP.findAll(body).toList()
                    val words = wordMatches.mapIndexedNotNull { index, match ->
                        val start = timestampToMillis(match.groupValues)
                        val end = wordMatches.getOrNull(index + 1)?.let {
                            timestampToMillis(it.groupValues)
                        } ?: (start + 500L)
                        val wordStart = match.range.last + 1
                        val wordEnd = wordMatches.getOrNull(index + 1)?.range?.first ?: body.length
                        val wordText = body.substring(wordStart, wordEnd)
                        if (wordText.isBlank()) null else LyricWord(start, end.coerceAtLeast(start), wordText)
                    }
                    val text = WORD_TIMESTAMP.replace(body, "").trim()
                    if (text.isEmpty()) emptySequence()
                    else if (validMatches.isEmpty()) sequenceOf(LyricLine(null, text, words))
                    else validMatches.asSequence().map { match ->
                        LyricLine(timestampToMillis(match.groupValues), text, words)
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
