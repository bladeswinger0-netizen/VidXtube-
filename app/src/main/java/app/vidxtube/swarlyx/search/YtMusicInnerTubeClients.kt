package app.vidxtube.swarlyx.search

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** Stable metadata identity used by search, radio, Room and playback. */
data class SwarlyxTrack(
    val videoId: String,
    val title: String,
    val artistName: String,
    val artistId: String?,
    val artworkUrl: String?,
    val durationMs: Long?,
    val watchUrl: String = "https://music.youtube.com/watch?v=$videoId",
    val albumName: String? = null
)

private fun highestResolutionArtwork(thumbnails: JSONArray?): String? {
    if (thumbnails == null || thumbnails.length() == 0) return null
    val best = (0 until thumbnails.length()).mapNotNull { index ->
        thumbnails.optJSONObject(index)?.let { item ->
            val url = item.optString("url").takeIf(String::isNotBlank) ?: return@let null
            val width = item.optInt("width", 0)
            val height = item.optInt("height", 0)
            Triple(url, width, height)
        }
    }.maxByOrNull { (_, width, height) -> width.toLong() * height.toLong() } ?: return null
    // YouTube Music commonly returns the same artwork endpoint with a small
    // requested rendition. Ask that endpoint for a high-resolution square.
    return best.first.replace(Regex("([=/])w[0-9]+-h[0-9]+"), "\$1w1200-h1200")
}

private object InnerTubeRequest {
    private val mediaType = "application/json; charset=utf-8".toMediaType()
    private const val CLIENT_VERSION = "1.20241127.01.00"
    fun context() = JSONObject().put("client", JSONObject()
        .put("clientName", "WEB_REMIX").put("clientVersion", CLIENT_VERSION)
        .put("hl", "en").put("gl", "IN"))
    fun build(url: String, payload: JSONObject): Request = Request.Builder().url(url)
        .post(payload.toString().toRequestBody(mediaType))
        .header("User-Agent", "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 Chrome/128 Safari/537.36")
        .header("Origin", "https://music.youtube.com")
        .header("Referer", "https://music.youtube.com/")
        .header("X-YouTube-Client-Name", "67")
        .header("X-YouTube-Client-Version", CLIENT_VERSION).build()
    fun runsText(value: JSONObject?): String? {
        val runs = value?.optJSONArray("runs") ?: return null
        return buildString { for (i in 0 until runs.length()) append(runs.optJSONObject(i)?.optString("text").orEmpty()) }
            .trim().takeIf(String::isNotBlank)
    }
    fun duration(value: String): Long? {
        val parts = value.split(':').mapNotNull(String::toLongOrNull)
        if (parts.size !in 2..3) return null
        return (if (parts.size == 3) parts[0] * 3600 + parts[1] * 60 + parts[2] else parts[0] * 60 + parts[1]) * 1000
    }
}

class YtMusicInnerTubeSearchClient(
    private val client: OkHttpClient = OkHttpClient.Builder().connectTimeout(10, TimeUnit.SECONDS).readTimeout(15, TimeUnit.SECONDS).build()
) {
    companion object { const val FILTER_SONGS = "EgWKAQIIAWoMEAMQBBAJEAoQBRAV" }

    suspend fun searchTracks(query: String, filterParams: String? = FILTER_SONGS): List<SwarlyxTrack> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        runCatching {
            val payload = JSONObject().put("context", InnerTubeRequest.context()).put("query", query.trim())
            if (!filterParams.isNullOrBlank()) payload.put("params", filterParams)
            client.newCall(InnerTubeRequest.build("https://music.youtube.com/youtubei/v1/search?prettyPrint=false", payload)).execute().use { response ->
                if (!response.isSuccessful) return@use emptyList()
                val out = mutableListOf<SwarlyxTrack>()
                walk(JSONObject(response.body?.string().orEmpty()), out)
                out.distinctBy(SwarlyxTrack::videoId)
            }
        }.getOrDefault(emptyList())
    }

    private fun walk(node: Any?, out: MutableList<SwarlyxTrack>) {
        when (node) {
            is JSONObject -> {
                node.optJSONObject("musicResponsiveListItemRenderer")?.let { parse(it)?.let(out::add); return }
                val keys = node.keys(); while (keys.hasNext()) walk(node.opt(keys.next()), out)
            }
            is JSONArray -> for (i in 0 until node.length()) walk(node.opt(i), out)
        }
    }

    private fun parse(item: JSONObject): SwarlyxTrack? {
        val id = item.optJSONObject("playlistItemData")?.optString("videoId")?.takeIf(String::isNotBlank)
            ?: item.optJSONObject("overlay")?.optJSONObject("musicItemThumbnailOverlayRenderer")
                ?.optJSONObject("content")?.optJSONObject("musicPlayButtonRenderer")
                ?.optJSONObject("playNavigationEndpoint")?.optJSONObject("watchEndpoint")?.optString("videoId")
                ?.takeIf(String::isNotBlank) ?: return null
        val columns = item.optJSONArray("flexColumns") ?: return null
        val title = InnerTubeRequest.runsText(columns.optJSONObject(0)
            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")?.optJSONObject("text")) ?: return null
        val runs = columns.optJSONObject(1)?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            ?.optJSONObject("text")?.optJSONArray("runs")
        var artist = "Unknown Artist"; var artistId: String? = null; var duration: Long? = null
        var albumName: String? = null
        if (runs != null) for (i in 0 until runs.length()) {
            val run = runs.optJSONObject(i) ?: continue
            val text = run.optString("text").trim()
            if (text.isBlank() || text in setOf("•", "&", ",")) continue
            val browse = run.optJSONObject("navigationEndpoint")?.optJSONObject("browseEndpoint")?.optString("browseId").orEmpty()
            when {
                browse.startsWith("UC") && artistId == null -> { artist = text; artistId = browse }
                browse.startsWith("MPRE") && albumName == null -> albumName = text
                text.matches(Regex("^\\d{1,2}:\\d{2}(:\\d{2})?$")) -> duration = InnerTubeRequest.duration(text)
                artist == "Unknown Artist" && text !in setOf("Song", "Video") -> artist = text
            }
        }
        val thumbs = item.optJSONObject("thumbnail")?.optJSONObject("musicThumbnailRenderer")
            ?.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
        val artwork = highestResolutionArtwork(thumbs)
        return SwarlyxTrack(id, title, artist, artistId, artwork, duration, albumName = albumName)
    }
}

class YtMusicRadioQueueClient(
    private val client: OkHttpClient = OkHttpClient.Builder().connectTimeout(10, TimeUnit.SECONDS).readTimeout(15, TimeUnit.SECONDS).build()
) {
    suspend fun fetchRadioQueue(seedVideoId: String, excludeVideoIds: Set<String> = emptySet()): List<SwarlyxTrack> = withContext(Dispatchers.IO) {
        if (seedVideoId.isBlank()) return@withContext emptyList()
        runCatching {
            val payload = JSONObject().put("context", InnerTubeRequest.context())
                .put("videoId", seedVideoId).put("playlistId", "RDAMVM$seedVideoId").put("isAudioOnly", true)
            client.newCall(InnerTubeRequest.build("https://music.youtube.com/youtubei/v1/next?prettyPrint=false", payload)).execute().use { response ->
                if (!response.isSuccessful) return@use emptyList()
                val out = mutableListOf<SwarlyxTrack>(); walkPanel(JSONObject(response.body?.string().orEmpty()), out)
                out.distinctBy(SwarlyxTrack::videoId).filter { it.videoId != seedVideoId && it.videoId !in excludeVideoIds }
            }
        }.getOrDefault(emptyList())
    }

    private fun walkPanel(node: Any?, out: MutableList<SwarlyxTrack>) {
        when (node) {
            is JSONObject -> {
                node.optJSONObject("playlistPanelVideoRenderer")?.let { parsePanel(it)?.let(out::add); return }
                val keys = node.keys(); while (keys.hasNext()) walkPanel(node.opt(keys.next()), out)
            }
            is JSONArray -> for (i in 0 until node.length()) walkPanel(node.opt(i), out)
        }
    }

    private fun parsePanel(item: JSONObject): SwarlyxTrack? {
        val id = item.optString("videoId").takeIf(String::isNotBlank) ?: return null
        val title = InnerTubeRequest.runsText(item.optJSONObject("title")) ?: return null
        val runs = item.optJSONObject("longBylineText")?.optJSONArray("runs")
        var artist = "Unknown Artist"; var artistId: String? = null
        if (runs != null) for (i in 0 until runs.length()) {
            val run = runs.optJSONObject(i) ?: continue; val value = run.optString("text").trim()
            val browse = run.optJSONObject("navigationEndpoint")?.optJSONObject("browseEndpoint")?.optString("browseId").orEmpty()
            if (value.isBlank() || value in setOf("•", "&", ",")) continue
            if (browse.startsWith("UC") && artistId == null) { artist = value; artistId = browse }
            else if (artist == "Unknown Artist") artist = value
        }
        val duration = InnerTubeRequest.runsText(item.optJSONObject("lengthText"))?.let(InnerTubeRequest::duration)
        val thumbs = item.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
        val artwork = highestResolutionArtwork(thumbs)
        return SwarlyxTrack(id, title, artist, artistId, artwork, duration)
    }
}
