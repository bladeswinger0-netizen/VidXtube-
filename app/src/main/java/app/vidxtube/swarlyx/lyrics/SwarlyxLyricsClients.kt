package app.vidxtube.swarlyx.lyrics

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class SwarlyxWordTiming(val text: String, val startTimeMs: Long, val endTimeMs: Long)
data class SwarlyxLyricLine(val timestampMs: Long, val text: String, val words: List<SwarlyxWordTiming> = emptyList())
data class SwarlyxTrackLyrics(
    val plainLyrics: String?,
    val syncedLines: List<SwarlyxLyricLine>,
    val isSynced: Boolean,
    val source: String = "LRCLIB",
    val submitterName: String? = null,
    val submitterKeyId: String? = null,
    val rawLyrics: String? = null
)

class LrclibLyricsRepository(
    private val client: OkHttpClient = OkHttpClient.Builder().connectTimeout(10, TimeUnit.SECONDS).readTimeout(15, TimeUnit.SECONDS).build()
) {
    private val cache = LinkedHashMap<String, SwarlyxTrackLyrics>(48, 0.75f, true)

    suspend fun getLyrics(titleRaw: String, artistRaw: String, durationSeconds: Long?): SwarlyxTrackLyrics? = withContext(Dispatchers.IO) {
        val title = titleRaw.replace(Regex("\\s*\\((official|lyrics|audio|video|hd|4k)[^)]*\\)", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s*\\[(official|lyrics|audio|video|hd|4k)[^]]*]", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s+(ft\\.|feat\\.|featuring)\\s+.*", RegexOption.IGNORE_CASE), "").trim()
        val artist = artistRaw.replace(Regex("\\s*-\\s*Topic$", RegexOption.IGNORE_CASE), "").trim()
        val key = "$title|$artist|${durationSeconds ?: 0}"
        synchronized(cache) { cache[key]?.let { return@withContext it } }
        val exact = runCatching {
            val url = "https://lrclib.net/api/get".toHttpUrl().newBuilder()
                .addQueryParameter("track_name", title).addQueryParameter("artist_name", artist)
                .apply { if ((durationSeconds ?: 0) > 0) addQueryParameter("duration", durationSeconds.toString()) }.build()
            client.newCall(Request.Builder().url(url).header("User-Agent", "SrotInfinity/3.0").build()).execute().use { response ->
                if (response.isSuccessful) response.body?.string()?.let { parse(JSONObject(it)) } else null
            }
        }.getOrNull()
        if (exact != null) { synchronized(cache) { cache[key] = exact }; return@withContext exact }
        val searched = runCatching {
            val url = "https://lrclib.net/api/search".toHttpUrl().newBuilder()
                .addQueryParameter("track_name", title).addQueryParameter("artist_name", artist).build()
            client.newCall(Request.Builder().url(url).header("User-Agent", "SrotInfinity/3.0").build()).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val array = JSONArray(response.body?.string().orEmpty())
                (0 until array.length()).mapNotNull { array.optJSONObject(it)?.let(::parse) }
                    .firstOrNull(SwarlyxTrackLyrics::isSynced) ?: (0 until array.length()).firstNotNullOfOrNull { array.optJSONObject(it)?.let(::parse) }
            }
        }.getOrNull()
        if (searched != null) synchronized(cache) { cache[key] = searched }
        searched
    }

    private fun parse(json: JSONObject): SwarlyxTrackLyrics? {
        val synced = json.optString("syncedLyrics").takeIf { it.isNotBlank() && it != "null" }
        val plain = json.optString("plainLyrics").takeIf { it.isNotBlank() && it != "null" }
        val regex = Regex("\\[(\\d{1,2}):(\\d{2})(?:\\.(\\d{1,3}))?](.*)")
        val lines = synced?.lineSequence()?.mapNotNull { raw ->
            val match = regex.find(raw.trim()) ?: return@mapNotNull null
            val minutes = match.groupValues[1].toLongOrNull() ?: 0L
            val seconds = match.groupValues[2].toLongOrNull() ?: 0L
            val fraction = match.groupValues[3]
            val millis = when (fraction.length) { 1 -> (fraction.toLongOrNull() ?: 0) * 100; 2 -> (fraction.toLongOrNull() ?: 0) * 10; 3 -> fraction.toLongOrNull() ?: 0; else -> 0 }
            SwarlyxLyricLine(minutes * 60_000 + seconds * 1_000 + millis, match.groupValues[4].trim().ifBlank { "♪" })
        }?.toList()?.sortedBy(SwarlyxLyricLine::timestampMs).orEmpty()
        return if (lines.isEmpty() && plain == null) null else SwarlyxTrackLyrics(plain, lines, lines.isNotEmpty())
    }
}

class YtMusicInnerTubeLyricsClient(
    private val client: OkHttpClient = OkHttpClient.Builder().connectTimeout(10, TimeUnit.SECONDS).readTimeout(15, TimeUnit.SECONDS).build()
) {
    private val jsonType = "application/json; charset=utf-8".toMediaType()
    private data class InnertubeClient(val name: String, val version: String, val headerName: String)

    private fun request(url: String, payload: JSONObject, clientSpec: InnertubeClient): Request =
        Request.Builder().url(url)
            .post(payload.toString().toRequestBody(jsonType))
            .header("Origin", "https://music.youtube.com")
            .header("Referer", "https://music.youtube.com/")
            .header("X-YouTube-Client-Name", clientSpec.headerName)
            .header("X-YouTube-Client-Version", clientSpec.version)
            .header("User-Agent", "Mozilla/5.0 Chrome/128 Safari/537.36").build()

    private fun context(clientSpec: InnertubeClient) = JSONObject().put(
        "client", JSONObject()
            .put("clientName", clientSpec.name)
            .put("clientVersion", clientSpec.version)
            .put("hl", "en").put("gl", "IN")
    )

    suspend fun getLyricsByVideoId(videoId: String): SwarlyxTrackLyrics? = withContext(Dispatchers.IO) {
        // WEB_REMIX is the stable public web client. ANDROID_MUSIC is a second
        // catalogue path used by the YouTube Music Android client; it may expose
        // timed lyrics unavailable from the web response.
        val clients = listOf(
            InnertubeClient("WEB_REMIX", "1.20241127.01.00", "67"),
            InnertubeClient("ANDROID_MUSIC", "7.29.52", "21")
        )
        var plainFallback: SwarlyxTrackLyrics? = null
        for (clientSpec in clients) {
            val browseId = runCatching {
                val payload = JSONObject().put("context", context(clientSpec)).put("videoId", videoId)
                client.newCall(request(
                    "https://music.youtube.com/youtubei/v1/next?prettyPrint=false", payload, clientSpec
                )).execute().use { response ->
                    if (!response.isSuccessful) return@use null
                    findBrowseId(JSONObject(response.body?.string().orEmpty()))
                }
            }.getOrNull() ?: continue

            val result = runCatching {
                val payload = JSONObject().put("context", context(clientSpec)).put("browseId", browseId)
                client.newCall(request(
                    "https://music.youtube.com/youtubei/v1/browse?prettyPrint=false", payload, clientSpec
                )).execute().use { response ->
                    if (!response.isSuccessful) return@use null
                    val root = JSONObject(response.body?.string().orEmpty())
                    val timed = mutableListOf<SwarlyxLyricLine>()
                    collectTimed(root, timed)
                    if (timed.isNotEmpty()) {
                        SwarlyxTrackLyrics(
                            timed.joinToString("\n") { it.text },
                            timed.sortedBy(SwarlyxLyricLine::timestampMs),
                            true,
                            source = "YouTube Music · ${clientSpec.name}"
                        )
                    } else {
                        collectPlain(root)?.let {
                            SwarlyxTrackLyrics(it, emptyList(), false, source = "YouTube Music · ${clientSpec.name}")
                        }
                    }
                }
            }.getOrNull()
            if (result?.isSynced == true && result.syncedLines.isNotEmpty()) return@withContext result
            if (plainFallback == null) plainFallback = result
        }
        plainFallback
    }

    private fun findBrowseId(node: Any?): String? {
        when (node) {
            is JSONObject -> {
                val id = node.optJSONObject("browseEndpoint")?.optString("browseId").orEmpty()
                if (id.startsWith("MPLYt")) return id
                val keys = node.keys(); while (keys.hasNext()) findBrowseId(node.opt(keys.next()))?.let { return it }
            }
            is JSONArray -> for (i in 0 until node.length()) findBrowseId(node.opt(i))?.let { return it }
        }
        return null
    }
    private fun collectTimed(node: Any?, out: MutableList<SwarlyxLyricLine>) {
        when (node) {
            is JSONObject -> {
                val array = node.optJSONArray("timedLyricsData")
                if (array != null) for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    val start = item.optJSONObject("cueRange")?.optString("startTimeMilliseconds")?.toLongOrNull() ?: continue
                    out += SwarlyxLyricLine(start, item.optString("lyricLine").trim().ifBlank { "♪" })
                } else { val keys = node.keys(); while (keys.hasNext()) collectTimed(node.opt(keys.next()), out) }
            }
            is JSONArray -> for (i in 0 until node.length()) collectTimed(node.opt(i), out)
        }
    }
    private fun collectPlain(node: Any?): String? {
        when (node) {
            is JSONObject -> {
                val runs = node.optJSONObject("musicDescriptionShelfRenderer")?.optJSONObject("description")?.optJSONArray("runs")
                if (runs != null) return (0 until runs.length()).joinToString("") { runs.optJSONObject(it)?.optString("text").orEmpty() }.trim().takeIf(String::isNotBlank)
                val keys = node.keys(); while (keys.hasNext()) collectPlain(node.opt(keys.next()))?.let { return it }
            }
            is JSONArray -> for (i in 0 until node.length()) collectPlain(node.opt(i))?.let { return it }
        }
        return null
    }
}


// Better Lyrics and Unison are queried before LRCLIB. Both endpoints are public,
// cache-first APIs; Unison attribution metadata is retained for the UI.
abstract class SwarlyxLyricsHttpClient(
    protected val httpClient: OkHttpClient
) {
    protected fun get(url: String, apiKey: String? = null): String? = runCatching {
        val builder = Request.Builder().url(url)
            .header("User-Agent", "Swarlyx-Android/3.0")
            .header("Accept", "application/json")
        apiKey?.trim()?.takeIf(String::isNotBlank)?.let { builder.header("X-API-Key", it) }
        val request = builder.build()
        httpClient.newCall(request).execute().use { response ->
            if (response.isSuccessful) response.body?.string()?.takeIf(String::isNotBlank) else null
        }
    }.getOrNull()

    protected fun parseTtml(ttml: String, source: String): SwarlyxTrackLyrics? {
        val pTag = Regex("""(?is)<p\b([^>]*)>(.*?)</p>""")
        val spanTag = Regex("""(?is)<span\b([^>]*)>(.*?)</span>""")
        fun attr(attrs: String, name: String): String? =
            Regex("""(?i)\b$name\s*=\s*["']([^"']+)["']""").find(attrs)?.groupValues?.get(1)
        fun time(raw: String?): Long? {
            val value = raw?.trim()?.removeSuffix("s") ?: return null
            val parts = value.split(":")
            return runCatching {
                when (parts.size) {
                    1 -> (parts[0].toDouble() * 1000.0).toLong()
                    2 -> parts[0].toLong() * 60_000L + (parts[1].toDouble() * 1000.0).toLong()
                    3 -> parts[0].toLong() * 3_600_000L + parts[1].toLong() * 60_000L +
                        (parts[2].toDouble() * 1000.0).toLong()
                    else -> null
                }
            }.getOrNull()?.takeIf { it >= 0L }
        }
        fun clean(raw: String, trim: Boolean = true): String {
            val value = raw.replace(Regex("""(?is)<br\s*/?>"""), " ")
                .replace(Regex("""(?is)<[^>]+>"""), "")
                .replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
                .replace("&quot;", "\"").replace("&apos;", "'")
            return if (trim) value.trim() else value
        }
        val lines = pTag.findAll(ttml).mapNotNull { p ->
            val attrs = p.groupValues[1]
            val inner = p.groupValues[2]
            val spanMatches = spanTag.findAll(inner).toList()
            val words = spanMatches.mapIndexedNotNull { index, span ->
                // Whitespace may sit between TTML spans, not inside either span.
                // Carry that separator onto the preceding timed word.
                val rawWord = clean(span.groupValues[2], trim = false)
                val start = time(attr(span.groupValues[1], "begin")) ?: return@mapIndexedNotNull null
                val end = time(attr(span.groupValues[1], "end")) ?: (start + 350L)
                if (rawWord.isBlank()) return@mapIndexedNotNull null
                val nextSpan = spanMatches.getOrNull(index + 1)
                val separator = nextSpan?.let { inner.substring(span.range.last + 1, it.range.first) }.orEmpty()
                val nextRaw = nextSpan?.groupValues?.get(2)?.let { clean(it).trim() }.orEmpty()
                val nextStartsWithPunctuation = nextRaw.firstOrNull()?.let { it in setOf(
                    ',', '.', '!', '?', ':', ';', '।', '॥', ')', ']', '}', '…'
                ) } == true
                val hasSpaceAfter = rawWord.lastOrNull()?.isWhitespace() == true ||
                    separator.any(Char::isWhitespace) ||
                    (nextSpan != null && !nextStartsWithPunctuation)
                val formattedWord = if (index < spanMatches.lastIndex && hasSpaceAfter) {
                    rawWord.trimEnd() + " "
                } else rawWord.trim()
                SwarlyxWordTiming(formattedWord, start, end.coerceAtLeast(start + 1L))
            }
            val text = if (words.isNotEmpty()) {
                words.joinToString("") { it.text }.replace(Regex("\\s+"), " ").trim()
            } else clean(inner).replace(Regex("\\s+"), " ").trim()
            if (text.isBlank()) return@mapNotNull null
            val start = time(attr(attrs, "begin")) ?: words.firstOrNull()?.startTimeMs ?: return@mapNotNull null
            SwarlyxLyricLine(start, text, words)
        }.toList().sortedBy(SwarlyxLyricLine::timestampMs)
        return lines.takeIf { it.isNotEmpty() }?.let {
            SwarlyxTrackLyrics(it.joinToString("\n") { line -> line.text }, it, true, "Better Lyrics · QQ", rawLyrics = ttml)
        }
    }

    protected fun parseLrc(raw: String, source: String): SwarlyxTrackLyrics? {
        val regex = Regex("""^\[(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?](.*)$""")
        val wordCue = Regex("""<((\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?)>""")
        fun cueMillis(match: MatchResult): Long? {
            val minutes = match.groupValues[2].toLongOrNull() ?: return null
            val seconds = match.groupValues[3].toLongOrNull() ?: return null
            if (seconds !in 0L..59L) return null
            val fraction = match.groupValues[4]
            val millis = when (fraction.length) {
                1 -> (fraction.toLongOrNull() ?: 0L) * 100L
                2 -> (fraction.toLongOrNull() ?: 0L) * 10L
                3 -> fraction.toLongOrNull() ?: 0L
                else -> 0L
            }
            return minutes * 60_000L + seconds * 1_000L + millis
        }
        val lines = raw.lineSequence().mapNotNull { sourceRow ->
            val row = sourceRow.trim()
            if (row.isBlank()) return@mapNotNull null
            val lineMatch = regex.find(row)
            val body = lineMatch?.groupValues?.get(4) ?: row
            val cues = wordCue.findAll(body).toList()
            if (cues.isNotEmpty()) {
                val words = cues.mapIndexedNotNull { index, cue ->
                    val start = cueMillis(cue) ?: return@mapIndexedNotNull null
                    val next = cues.getOrNull(index + 1)?.let(::cueMillis)
                    val from = cue.range.last + 1
                    val until = cues.getOrNull(index + 1)?.range?.first ?: body.length
                    val text = body.substring(from, until).trim()
                    if (text.isBlank()) null
                    else SwarlyxWordTiming(text, start, (next ?: (start + 500L)).coerceAtLeast(start + 1L))
                }
                if (words.isEmpty()) return@mapNotNull null
                val start = lineMatch?.let { cueMillis(it) } ?: words.first().startTimeMs
                SwarlyxLyricLine(start, words.joinToString(" ") { it.text }.trim(), words)
            } else {
                val match = lineMatch ?: return@mapNotNull null
                val start = cueMillis(match) ?: return@mapNotNull null
                val text = match.groupValues[4].trim()
                if (text.isBlank()) null else SwarlyxLyricLine(start, text)
            }
        }.toList().sortedBy(SwarlyxLyricLine::timestampMs)
        return lines.takeIf { it.isNotEmpty() }?.let {
            SwarlyxTrackLyrics(it.joinToString("\n") { line -> line.text }, it, true, "Better Lyrics · QQ", rawLyrics = raw)
        }
    }

    protected fun parsePayloadLyrics(
        raw: String, format: String, source: String,
        submitterName: String? = null, submitterKeyId: String? = null
    ): SwarlyxTrackLyrics? {
        val parsed = when (format.lowercase()) {
            "ttml" -> parseTtml(raw, source)
            "lrc" -> parseLrc(raw, source)
            "plain" -> SwarlyxTrackLyrics(raw.trim(), emptyList(), false, source)
            else -> parseLrc(raw, source)
        } ?: return null
        return parsed.copy(submitterName = submitterName, submitterKeyId = submitterKeyId, rawLyrics = raw)
    }
}

class BetterLyricsAndUnisonClient(
    client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS).readTimeout(12, TimeUnit.SECONDS)
        .callTimeout(15, TimeUnit.SECONDS).build(),
    private val betterLyricsApiKey: String? = null
) : SwarlyxLyricsHttpClient(client) {

    suspend fun getBetterLyrics(
        videoId: String,
        title: String,
        artist: String,
        durationSeconds: Long?,
        albumName: String? = null
    ): SwarlyxTrackLyrics? = withContext(Dispatchers.IO) {
        val queryPairs = buildQueryPairs(title, artist)
        if (queryPairs.isEmpty()) return@withContext null

        // Better Lyrics is cache-key sensitive: preserve the original title
        // and clean artist variants while trying regional upload title suffixes.
        val endpoints = listOf(
            "getLyrics" to "ttml",
            "ttml/getLyrics" to "ttml",
            "kugou/getLyrics" to "kugou",
            "qq/getLyrics" to "qq",
            "legacy/getLyrics" to "legacy"
        )
        var bestCandidate: SwarlyxTrackLyrics? = null
        fun score(candidate: SwarlyxTrackLyrics): Long {
            val wordLines = candidate.syncedLines.count { it.words.isNotEmpty() }
            val words = candidate.syncedLines.sumOf { it.words.size }
            return when {
                !candidate.isSynced || candidate.syncedLines.isEmpty() -> 0L
                words > 0 -> 1_000_000L + wordLines * 10_000L + words * 100L + candidate.syncedLines.size
                else -> 100_000L + candidate.syncedLines.size
            }
        }
        for ((songQuery, artistQuery) in queryPairs) {
            for ((path, format) in endpoints) {
                val builder = "https://api.betterlyrics.org".toHttpUrl().newBuilder()
                    .addPathSegments(path)
                    .addQueryParameter("s", songQuery)
                    .addQueryParameter("a", artistQuery)
                    .apply { albumName?.trim()?.takeIf(String::isNotBlank)?.let { addQueryParameter("al", it) } }
                    .apply { videoId.trim().takeIf(String::isNotBlank)?.let { addQueryParameter("v", it) } }
                    .apply {
                        if (durationSeconds != null && durationSeconds > 0L) {
                            addQueryParameter("d", durationSeconds.toString())
                        }
                    }
                val payload = get(builder.build().toString(), betterLyricsApiKey) ?: continue
                val json = runCatching { JSONObject(payload) }.getOrNull() ?: continue
                when (format) {
                    "ttml" -> {
                        val ttml = json.optString("ttml").takeIf { it.isNotBlank() && it != "null" }
                        if (ttml != null) parseTtml(ttml, "Better Lyrics · TTML")?.let { candidate ->
                            if (bestCandidate == null || score(candidate) > score(bestCandidate!!)) bestCandidate = candidate
                        }
                    }
                    "qq" -> {
                        val qrc = json.optString("lyrics").takeIf { it.isNotBlank() && it != "null" }
                        if (qrc != null) parseQrc(qrc, songQuery, artistQuery)?.let { candidate ->
                            if (bestCandidate == null || score(candidate) > score(bestCandidate!!)) bestCandidate = candidate
                        }
                    }
                    "kugou" -> {
                        val lrc = json.optString("lyrics").takeIf { it.isNotBlank() && it != "null" }
                        if (lrc != null) parseLrc(lrc, "Better Lyrics · Kugou")?.let { candidate ->
                            if (bestCandidate == null || score(candidate) > score(bestCandidate!!)) bestCandidate = candidate
                        }
                    }
                    "legacy" -> {
                        val rawLyrics = sequenceOf("ttml", "lyrics", "lrc", "plainLyrics")
                            .map { json.optString(it).takeIf(String::isNotBlank) }
                            .firstOrNull { it != null && it != "null" }
                        if (rawLyrics != null) {
                            (parseTtml(rawLyrics, "Better Lyrics · Legacy")
                                ?: parseLrc(rawLyrics, "Better Lyrics · Legacy")
                                ?: SwarlyxTrackLyrics(rawLyrics.trim(), emptyList(), false, "Better Lyrics · Legacy"))
                                .let { candidate ->
                                    if (bestCandidate == null || score(candidate) > score(bestCandidate!!)) bestCandidate = candidate
                                }
                        }
                    }
                }
            }
        }
        bestCandidate
    }

    /**
     * Better Lyrics' QQ endpoint returns QRC XML, not LRC. In QRC each word's
     * text precedes its (startMs,durationMs) token; preserving that text exactly
     * is essential for languages where whitespace is meaningful.
     */
    internal fun parseQrc(raw: String, title: String, artist: String): SwarlyxTrackLyrics? {
        val envelope = Regex("""(?is)LyricContent="([\s\S]*?)"\s*(?:/?>|[a-zA-Z]+=)""")
            .find(raw)?.groupValues?.get(1) ?: raw
        val body = envelope.replace("&quot;", "\"").replace("&amp;", "&")
            .replace("&lt;", "<").replace("&gt;", ">").replace("&apos;", "'")
        val lineHeader = Regex("""^\[(\d+),(\d+)](.*)$""")
        val wordToken = Regex("""\((\d+),(\d+)\)""")
        val lines = body.lineSequence().mapNotNull { rawLine ->
            val match = lineHeader.find(rawLine.trim()) ?: return@mapNotNull null
            val lineStart = match.groupValues[1].toLongOrNull() ?: return@mapNotNull null
            val rest = match.groupValues[3]
            val tokens = wordToken.findAll(rest).toList()
            if (tokens.isEmpty()) return@mapNotNull null
            val words = tokens.mapIndexedNotNull { index, token ->
                val start = token.groupValues[1].toLongOrNull() ?: return@mapIndexedNotNull null
                val duration = token.groupValues[2].toLongOrNull()?.coerceAtLeast(1L) ?: 1L
                val from = if (index == 0) 0 else tokens[index - 1].range.last + 1
                val text = rest.substring(from, token.range.first)
                if (text.isBlank()) null else SwarlyxWordTiming(text, start, start + duration)
            }
            val text = words.joinToString("") { it.text }.trim()
            if (text.isBlank()) return@mapNotNull null
            val normalized = text.lowercase().replace(Regex("""[^\p{L}\p{N}]+"""), "")
            val titleKey = title.lowercase().replace(Regex("""[^\p{L}\p{N}]+"""), "")
            val artistKey = artist.lowercase().replace(Regex("""[^\p{L}\p{N}]+"""), "")
            if (normalized == titleKey || normalized == artistKey) return@mapNotNull null
            SwarlyxLyricLine(lineStart, text, words)
        }.toList().sortedBy(SwarlyxLyricLine::timestampMs)
        return lines.takeIf { it.isNotEmpty() }?.let {
            SwarlyxTrackLyrics(it.joinToString("\n") { line -> line.text }, it, true, "Better Lyrics · QQ", rawLyrics = raw)
        }
    }

    suspend fun getUnisonLyrics(videoId: String): SwarlyxTrackLyrics? = withContext(Dispatchers.IO) {
        val id = videoId.trim()
        if (id.isBlank()) return@withContext null
        val url = "https://unison.boidu.dev/lyrics".toHttpUrl().newBuilder()
            .addQueryParameter("v", id).build()
        val raw = get(url.toString()) ?: return@withContext null
        parseUnison(raw)
    }

    private fun parseUnison(raw: String): SwarlyxTrackLyrics? {
        val root = runCatching { JSONObject(raw) }.getOrNull() ?: return null
        if (!root.optBoolean("success", false)) return null
        val data = root.optJSONObject("data") ?: return null
        val body = data.optString("lyrics").takeIf { it.isNotBlank() && it != "null" } ?: return null
        val submitter = data.optJSONObject("submitter")
        val name = submitter?.optString("name")?.takeIf { it.isNotBlank() && it != "null" }
            ?: data.optString("submitterName").takeIf { it.isNotBlank() && it != "null" }
            ?: "Community Contributor"
        val keyId = submitter?.optString("keyId")?.takeIf { it.isNotBlank() && it != "null" }
            ?: data.optString("submitterKeyId").takeIf { it.isNotBlank() && it != "null" }
        return parsePayloadLyrics(body, data.optString("format", "lrc"), "Unison", name, keyId)
    }

    private val recordLabels = setOf(
        "t-series", "zee music company", "sony music india", "saregama music",
        "tips official", "yrf", "desi melodies", "speed records", "white hill music",
        "jass records", "vyrl originals", "warner music india", "universal music india"
    )

    private fun sanitizeQuery(raw: String): String = raw
        .replace(Regex("""\(.*?\)|\[.*?]"""), "")
        .replace(Regex("""\s+"""), " ")
        .trim()

    private fun sanitizePrimaryArtist(raw: String): String = raw
        .replace(Regex("""\s*-\s*Topic$""", RegexOption.IGNORE_CASE), "")
        .split(",", "&", " feat.", " ft.", " featuring ", " x ")
        .firstOrNull()?.trim().orEmpty()

    private fun buildQueryPairs(rawTitle: String, rawArtist: String): List<Pair<String, String>> {
        val noTopicArtist = rawArtist
            .replace(Regex("""\s*-\s*Topic$""", RegexOption.IGNORE_CASE), "")
            .trim()
        val cleanTitle = sanitizeQuery(rawTitle)
        val primaryArtist = sanitizePrimaryArtist(noTopicArtist)
        val pairs = linkedSetOf<Pair<String, String>>()
        if (cleanTitle.isNotBlank() && noTopicArtist.isNotBlank()) pairs.add(cleanTitle to noTopicArtist)
        if (cleanTitle.isNotBlank() && primaryArtist.isNotBlank()) pairs.add(cleanTitle to primaryArtist)
        if (rawTitle.isNotBlank() && noTopicArtist.isNotBlank()) pairs.add(rawTitle.trim() to noTopicArtist)

        val normalizedArtist = noTopicArtist.lowercase().replace(Regex("""[^a-z0-9]+"""), " ").trim()
        val isLabel = normalizedArtist in recordLabels.map { it.replace("-", " ") }.toSet()
        if (isLabel || rawTitle.contains(" - ") || rawTitle.contains("|")) {
            val parts = sanitizeQuery(rawTitle).split(" - ", "|").map(String::trim).filter(String::isNotBlank)
            if (parts.size >= 2) {
                val extractedSong = parts.first()
                val extractedSinger = sanitizePrimaryArtist(parts.drop(1).joinToString(" "))
                if (extractedSong.isNotBlank() && extractedSinger.isNotBlank()) {
                    pairs.add(extractedSong to extractedSinger)
                }
            }
        }
        return pairs.toList()
    }
}
