package app.vidxtube.core.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.HttpUrl.Companion.toHttpUrl
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Optional off-device FastAPI provider. A blank endpoint disables it; callers
 * retain the native Better Lyrics/LRCLIB waterfall as their normal fallback.
 */
internal class SwarlyxLyricsEngineProvider(
    private val baseUrl: String,
    private val client: OkHttpClient
) {
    suspend fun findLyrics(
        title: String,
        artist: String,
        album: String?,
        durationMs: Long?,
        videoId: String?
    ): LyricsDocument? = withContext(Dispatchers.IO) {
        val base = baseUrl.trim().trimEnd('/').takeIf(String::isNotBlank)
            ?: return@withContext null
        val durationSeconds = durationMs?.takeIf { it > 0L }?.let { (it + 500L) / 1_000L } ?: 0L
        val url = runCatching {
            base.toHttpUrl().newBuilder()
                .addPathSegments("v1/lyrics")
                .addQueryParameter("title", title)
                .addQueryParameter("artist", artist)
                .addQueryParameter("album", album.orEmpty())
                .addQueryParameter("duration", durationSeconds.toString())
                .apply { if (!videoId.isNullOrBlank()) addQueryParameter("video_id", videoId) }
                .build()
        }.getOrNull() ?: return@withContext null
        if (url.scheme != "https") return@withContext null
        val request = Request.Builder().url(url)
            .header("User-Agent", "Swarlyx/1.3 (Android lyrics lookup)")
            .get().build()
        try {
            client.newCall(request).apply { timeout().timeout(6, TimeUnit.SECONDS) }
                .execute().use { response ->
                    if (!response.isSuccessful || response.body?.contentLength()?.let { it > MAX_RESPONSE_BYTES } == true) {
                        return@withContext null
                    }
                    val payload = response.body?.string()?.takeIf(String::isNotBlank)
                        ?: return@withContext null
                    parseResponse(payload, title, artist, durationMs, videoId)
                }
        } catch (_: IOException) {
            null
        }
    }

    companion object {
        private const val MAX_RESPONSE_BYTES = 1_500_000L

        internal fun parseResponse(
            response: String,
            title: String,
            artist: String,
            durationMs: Long?,
            videoId: String?
        ): LyricsDocument? {
            val root = runCatching { Json.parseToJsonElement(response).jsonObject }.getOrNull()
                ?: return null
            fun string(key: String): String =
                root[key]?.jsonPrimitive?.contentOrNull.orEmpty()
            val format = string("format")
            val source = string("source")
            val lyrics = string("lyrics").takeIf(String::isNotBlank) ?: return null
            if (source == "betterlyrics") {
                val endpoint = string("endpoint").ifBlank {
                    when (format) {
                        "ttml" -> "/getLyrics"
                        "qrc" -> "/qq/getLyrics"
                        "lrc" -> "/kugou/getLyrics"
                        else -> return null
                    }
                }
                val key = if (format == "ttml") "ttml" else "lyrics"
                val body = buildJsonObject {
                    put(key, lyrics)
                    root["score"]?.jsonPrimitive?.doubleOrNull?.let { put("score", it) }
                }.toString()
                return BetterLyricsProvider.parsePayload(
                    body, endpoint, title, artist, durationMs, videoId
                )
            }
            val lines = when (format) {
                "lrc" -> LyricsRepository.parseLrcLines(lyrics)
                "plain" -> LyricsRepository.parsePlainLines(lyrics)
                else -> return null
            }
            if (lines.isEmpty()) return null
            val synced = format == "lrc" && lines.any { it.timestampMs != null }
            val provider = when (source) {
                "lrclib" -> "Python Lyrics Engine · LRCLIB"
                "syncedlyrics" -> "Python Lyrics Engine · syncedlyrics"
                else -> "Python Lyrics Engine · $source"
            }
            return LyricsDocument(title, artist, lines, synced, provider, lyrics)
        }
    }
}
