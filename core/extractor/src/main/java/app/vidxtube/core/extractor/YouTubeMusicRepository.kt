package app.vidxtube.core.extractor

import app.vidxtube.core.model.AudioSearchPage
import app.vidxtube.core.model.AudioTrack
import app.vidxtube.core.model.SearchContinuation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import java.net.URI

/**
 * YouTube Music search adapter backed by NewPipeExtractor's dedicated
 * YoutubeMusicSearchExtractor (not the ordinary video search endpoint).
 *
 * Only canonical YouTube video IDs are retained. Expiring media URLs are
 * deliberately resolved at playback time and never persisted in the library.
 */
class YouTubeMusicRepository {

    suspend fun searchSongs(
        query: String,
        continuation: SearchContinuation? = null
    ): AudioSearchPage = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim()
        require(cleanQuery.isNotEmpty()) { "Music search query cannot be empty" }
        NewPipeRuntime.initialize()

        val service = ServiceList.YouTube
        val handler = service.searchQHFactory.fromQuery(
            cleanQuery,
            listOf(YoutubeSearchQueryHandlerFactory.MUSIC_SONGS),
            ""
        )
        val extractor = service.getSearchExtractor(handler)
        val page = if (continuation == null) {
            extractor.fetchPage()
            extractor.initialPage
        } else {
            extractor.getPage(Page(continuation.url, continuation.token))
        }

        AudioSearchPage(
            tracks = page.items.asSequence()
                .filter { it.infoType == InfoItem.InfoType.STREAM }
                .filterIsInstance<StreamInfoItem>()
                .mapNotNull(::toAudioTrack)
                .distinctBy(AudioTrack::videoId)
                .toList(),
            continuation = page.nextPage.toAudioContinuation()
                .takeUnless { continuation != null && it == continuation }
        )
    }

    suspend fun searchMusicVideos(
        query: String,
        continuation: SearchContinuation? = null
    ): AudioSearchPage = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim()
        require(cleanQuery.isNotEmpty()) { "Music video search query cannot be empty" }
        NewPipeRuntime.initialize()

        val service = ServiceList.YouTube
        val handler = service.searchQHFactory.fromQuery(
            cleanQuery,
            listOf(YoutubeSearchQueryHandlerFactory.MUSIC_VIDEOS),
            ""
        )
        val extractor = service.getSearchExtractor(handler)
        val page = if (continuation == null) {
            extractor.fetchPage()
            extractor.initialPage
        } else {
            extractor.getPage(Page(continuation.url, continuation.token))
        }

        AudioSearchPage(
            tracks = page.items.asSequence()
                .filter { it.infoType == InfoItem.InfoType.STREAM }
                .filterIsInstance<StreamInfoItem>()
                .mapNotNull(::toAudioTrack)
                .distinctBy(AudioTrack::videoId)
                .toList(),
            continuation = page.nextPage.toAudioContinuation()
                .takeUnless { continuation != null && it == continuation }
        )
    }

    private fun toAudioTrack(item: StreamInfoItem): AudioTrack? {
        val uri = runCatching { URI(item.url) }.getOrNull() ?: return null
        if (!uri.scheme.equals("https", ignoreCase = true)) return null
        if (uri.host?.lowercase() !in setOf(
                "youtube.com", "www.youtube.com", "m.youtube.com", "music.youtube.com"
            )
        ) return null

        val videoId = uri.rawQuery.orEmpty().split('&')
            .firstOrNull { it.substringBefore('=') == "v" }
            ?.substringAfter('=', "")
            ?.takeIf { it.matches(Regex("[A-Za-z0-9_-]{11}")) }
            ?: return null

        val canonicalUrl = "https://www.youtube.com/watch?v=$videoId"
        val artistUrl = item.uploaderUrl?.takeIf { it.startsWith("https://") }
        val artistId = artistUrl?.let { url ->
            Regex("""(?:/channel/|/@)([A-Za-z0-9_-]{3,})""")
                .find(url)?.groupValues?.get(1)
        }

        return AudioTrack(
            videoId = videoId,
            title = item.name.trim().takeIf(String::isNotEmpty) ?: return null,
            artistName = item.uploaderName?.trim()?.takeIf(String::isNotEmpty),
            artistId = artistId,
            artworkUrl = item.thumbnails.firstOrNull()?.url
                ?.takeIf { it.startsWith("https://") },
            durationMs = item.duration.takeIf { it >= 0L }?.let { seconds ->
                seconds.coerceAtMost(Long.MAX_VALUE / 1_000L) * 1_000L
            },
            watchUrl = canonicalUrl
        )
    }

    private fun Page?.toAudioContinuation(): SearchContinuation? {
        val page = this ?: return null
        val url = page.url?.takeIf { it.isNotBlank() && it.length <= 16_384 } ?: return null
        val token = page.id?.takeIf { it.isNotBlank() && it.length <= 65_536 } ?: return null
        return SearchContinuation(url, token)
    }
}
