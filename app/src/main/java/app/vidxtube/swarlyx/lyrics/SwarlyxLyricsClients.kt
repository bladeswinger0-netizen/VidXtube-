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

data class SwarlyxLyricLine(val timestampMs: Long, val text: String)
data class SwarlyxTrackLyrics(val plainLyrics: String?, val syncedLines: List<SwarlyxLyricLine>, val isSynced: Boolean)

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
    private fun request(url: String, payload: JSONObject): Request = Request.Builder().url(url)
        .post(payload.toString().toRequestBody(jsonType))
        .header("Origin", "https://music.youtube.com").header("Referer", "https://music.youtube.com/")
        .header("X-YouTube-Client-Name", "67").header("X-YouTube-Client-Version", "1.20241127.01.00")
        .header("User-Agent", "Mozilla/5.0 Chrome/128 Safari/537.36").build()
    private fun context() = JSONObject().put("client", JSONObject().put("clientName", "WEB_REMIX")
        .put("clientVersion", "1.20241127.01.00").put("hl", "en").put("gl", "IN"))

    suspend fun getLyricsByVideoId(videoId: String): SwarlyxTrackLyrics? = withContext(Dispatchers.IO) {
        val browseId = runCatching {
            val payload = JSONObject().put("context", context()).put("videoId", videoId)
            client.newCall(request("https://music.youtube.com/youtubei/v1/next?prettyPrint=false", payload)).execute().use { response ->
                if (!response.isSuccessful) return@use null
                findBrowseId(JSONObject(response.body?.string().orEmpty()))
            }
        }.getOrNull() ?: return@withContext null
        runCatching {
            val payload = JSONObject().put("context", context()).put("browseId", browseId)
            client.newCall(request("https://music.youtube.com/youtubei/v1/browse?prettyPrint=false", payload)).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val root = JSONObject(response.body?.string().orEmpty())
                val timed = mutableListOf<SwarlyxLyricLine>(); collectTimed(root, timed)
                if (timed.isNotEmpty()) SwarlyxTrackLyrics(timed.joinToString("\n") { it.text }, timed.sortedBy(SwarlyxLyricLine::timestampMs), true)
                else collectPlain(root)?.let { SwarlyxTrackLyrics(it, emptyList(), false) }
            }
        }.getOrNull()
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
