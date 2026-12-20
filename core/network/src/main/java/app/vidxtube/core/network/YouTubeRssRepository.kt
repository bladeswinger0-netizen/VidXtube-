package app.vidxtube.core.network

import app.vidxtube.core.model.Video
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import javax.xml.parsers.DocumentBuilderFactory

class YouTubeRssRepository {
    suspend fun latestForChannel(channelId: String): Result<List<Video>> = withContext(Dispatchers.IO) {
        try {
            require(channelId.matches(Regex("UC[A-Za-z0-9_-]{20,}"))) { "Invalid YouTube channel ID" }
            val url = "https://www.youtube.com/feeds/videos.xml?channel_id=$channelId"
            val request = Request.Builder().url(url).header("User-Agent", "VidXtube/0.1 (Android)").build()
            val videos = HttpClientProvider.client.newCall(request).execute().use { response ->
                check(response.isSuccessful) { "RSS request failed: HTTP ${response.code}" }
                val body = response.body?.bytes() ?: error("Empty RSS response")
                parse(body)
            }
            Result.success(videos)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    private fun parse(xml: ByteArray): List<Video> {
        val factory = DocumentBuilderFactory.newInstance().apply {
            setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
            setFeature("http://xml.org/sax/features/external-general-entities", false)
            setFeature("http://xml.org/sax/features/external-parameter-entities", false)
            setXIncludeAware(false)
            isExpandEntityReferences = false
        }
        val doc = factory.newDocumentBuilder().parse(ByteArrayInputStream(xml))
        val entries = doc.getElementsByTagName("entry")
        return (0 until entries.length).mapNotNull { index ->
            val entry = entries.item(index) as? Element ?: return@mapNotNull null
            fun text(tag: String): String? = entry.getElementsByTagName(tag).item(0)?.textContent
            val idUrl = text("yt:videoId")?.let { "https://www.youtube.com/watch?v=$it" } ?: text("link")
            val videoId = text("yt:videoId") ?: return@mapNotNull null
            Video(
                id = videoId,
                title = text("title") ?: "Untitled video",
                channelId = text("yt:channelId"),
                channelName = text("name"),
                thumbnailUrl = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg",
                durationSeconds = null,
                publishedAtEpochMs = text("published")?.let { runCatching { java.time.Instant.parse(it).toEpochMilli() }.getOrNull() },
                url = idUrl ?: "https://www.youtube.com/watch?v=$videoId"
            )
        }
    }
}
