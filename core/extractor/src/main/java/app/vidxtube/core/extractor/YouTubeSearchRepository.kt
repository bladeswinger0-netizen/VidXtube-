package app.vidxtube.core.extractor

import app.vidxtube.core.model.SearchContinuation
import app.vidxtube.core.model.Video
import app.vidxtube.core.model.YouTubePlaylistPage
import app.vidxtube.core.model.YouTubePlaylistSearchPage
import app.vidxtube.core.model.YouTubePlaylistSummary
import app.vidxtube.core.model.YouTubePlaylistVideoPage
import app.vidxtube.core.model.YouTubeChannelSummary
import app.vidxtube.core.model.YouTubeChannelSearchPage
import app.vidxtube.core.model.YouTubeSearchPage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.channel.ChannelInfoItem
import org.schabi.newpipe.extractor.channel.ChannelInfo
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabInfo
import org.schabi.newpipe.extractor.linkhandler.ListLinkHandler
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

/**
 * YouTube discovery backed by NewPipeExtractor.
 *
 * Search is deliberately paged: callers decide when to request another page,
 * rather than walking an unbounded result set on the UI thread.
 */
class YouTubeSearchRepository {

    suspend fun searchVideos(
        query: String,
        continuation: SearchContinuation? = null
    ): YouTubeSearchPage = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim()
        require(cleanQuery.isNotEmpty()) { "Search query cannot be empty" }
        NewPipeRuntime.initialize()

        val service = ServiceList.YouTube
        val handler = service.searchQHFactory.fromQuery(
            cleanQuery,
            listOf(YoutubeSearchQueryHandlerFactory.VIDEOS),
            ""
        )
        val extractor = service.getSearchExtractor(handler)
        val page = if (continuation == null) {
            extractor.fetchPage()
            extractor.initialPage
        } else {
            extractor.getPage(Page(continuation.url, continuation.token))
        }

        YouTubeSearchPage(
            videos = page.items.asSequence()
                .filter { it.infoType == InfoItem.InfoType.STREAM }
                .filterIsInstance<StreamInfoItem>()
                .mapNotNull(::toVideo)
                .distinctBy { it.id }
                .toList(),
            continuation = page.nextPage.toContinuation().takeUnless { continuation != null && it == continuation }
        )
    }

    suspend fun searchPlaylists(
        query: String,
        continuation: SearchContinuation? = null
    ): YouTubePlaylistSearchPage = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim()
        require(cleanQuery.isNotEmpty()) { "Search query cannot be empty" }
        NewPipeRuntime.initialize()

        val service = ServiceList.YouTube
        val handler = service.searchQHFactory.fromQuery(
            cleanQuery,
            listOf(YoutubeSearchQueryHandlerFactory.PLAYLISTS),
            ""
        )
        val extractor = service.getSearchExtractor(handler)
        val page = if (continuation == null) {
            extractor.fetchPage()
            extractor.initialPage
        } else {
            extractor.getPage(Page(continuation.url, continuation.token))
        }

        YouTubePlaylistSearchPage(
            playlists = page.items.asSequence()
                .filter { it.infoType == InfoItem.InfoType.PLAYLIST }
                .filterIsInstance<PlaylistInfoItem>()
                .mapNotNull(::toPlaylistSummary)
                .distinctBy { it.id }
                .toList(),
            continuation = page.nextPage.toContinuation().takeUnless { continuation != null && it == continuation }
        )
    }

    suspend fun searchChannels(
        query: String,
        continuation: SearchContinuation? = null
    ): YouTubeChannelSearchPage = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim()
        require(cleanQuery.isNotEmpty()) { "Search query cannot be empty" }
        NewPipeRuntime.initialize()
        val service = ServiceList.YouTube
        val handler = service.searchQHFactory.fromQuery(
            cleanQuery,
            listOf(YoutubeSearchQueryHandlerFactory.CHANNELS),
            ""
        )
        val extractor = service.getSearchExtractor(handler)
        val page = if (continuation == null) {
            extractor.fetchPage()
            extractor.initialPage
        } else {
            extractor.getPage(Page(continuation.url, continuation.token))
        }
        YouTubeChannelSearchPage(
            channels = page.items.asSequence()
                .filter { it.infoType == InfoItem.InfoType.CHANNEL }
                .filterIsInstance<ChannelInfoItem>()
                .mapNotNull(::toChannelSummary)
                .distinctBy { it.id }
                .toList(),
            continuation = page.nextPage.toContinuation()
                .takeUnless { continuation != null && it == continuation }
        )
    }


    suspend fun loadChannelProfile(url: String): app.vidxtube.core.model.YouTubeChannelProfile = withContext(Dispatchers.IO) {
        require(url.startsWith("https://") && URI(url).host?.lowercase()?.let { it in setOf("youtube.com", "www.youtube.com", "m.youtube.com") } == true) {
            "Channel URL must belong to YouTube"
        }
        NewPipeRuntime.initialize()
        val info = ChannelInfo.getInfo(ServiceList.YouTube, url)
        val channelId = info.id.takeIf { it.matches(Regex("UC[A-Za-z0-9_-]{20,}")) }
            ?: error("YouTube did not return a valid channel ID")
        val profileUrl = info.url.takeIf { it.isNotBlank() } ?: url
        val summary = YouTubeChannelSummary(
            id = channelId,
            name = info.name,
            thumbnailUrl = info.avatars.firstOrNull()?.url,
            url = profileUrl,
            subscriberCount = info.subscriberCount.takeIf { it >= 0L },
            videoCount = null,
            verified = info.isVerified
        )
        app.vidxtube.core.model.YouTubeChannelProfile(
            channel = summary,
            description = info.description,
            avatarUrl = info.avatars.firstOrNull()?.url,
            bannerUrl = info.banners.firstOrNull()?.url,
            tabs = info.tabs.mapNotNull { handler ->
                val filter = handler.contentFilters.firstOrNull()?.lowercase()
                    ?: handler.url.substringAfterLast('/').substringBefore('?').lowercase()
                val label = channelTabLabel(filter)
                if (label.isBlank()) null else app.vidxtube.core.model.YouTubeChannelTab(
                    id = filter,
                    label = label,
                    url = handler.url
                )
            }.distinctBy { it.id }
        )
    }

    suspend fun loadChannelTab(url: String): app.vidxtube.core.model.YouTubeChannelTabPage = withContext(Dispatchers.IO) {
        NewPipeRuntime.initialize()
        val service = ServiceList.YouTube
        val handler = service.channelTabLHFactory.fromUrl(url)
        val info = ChannelTabInfo.getInfo(service, handler)
        mapChannelTabItems(info.relatedItems, info.nextPage.toContinuation())
    }

    suspend fun loadMoreChannelTab(
        url: String,
        continuation: SearchContinuation
    ): app.vidxtube.core.model.YouTubeChannelTabPage = withContext(Dispatchers.IO) {
        NewPipeRuntime.initialize()
        val service = ServiceList.YouTube
        val handler = service.channelTabLHFactory.fromUrl(url)
        val page = ChannelTabInfo.getMoreItems(service, handler, Page(continuation.url, continuation.token))
        mapChannelTabItems(page.items, page.nextPage.toContinuation().takeUnless { it == continuation })
    }

    private fun mapChannelTabItems(
        items: List<InfoItem>,
        continuation: SearchContinuation?
    ): app.vidxtube.core.model.YouTubeChannelTabPage {
        val videos = items.asSequence()
            .filter { it.infoType == InfoItem.InfoType.STREAM }
            .filterIsInstance<StreamInfoItem>()
            .mapNotNull(::toVideo)
            .distinctBy { it.id }
            .toList()
        val playlists = items.asSequence()
            .filter { it.infoType == InfoItem.InfoType.PLAYLIST }
            .filterIsInstance<PlaylistInfoItem>()
            .mapNotNull(::toPlaylistSummary)
            .distinctBy { it.id }
            .toList()
        return app.vidxtube.core.model.YouTubeChannelTabPage(videos, playlists, continuation)
    }

    suspend fun loadPlaylist(url: String): YouTubePlaylistPage = withContext(Dispatchers.IO) {
        val cleanUrl = requirePlaylistUrl(url)
        NewPipeRuntime.initialize()
        val service = ServiceList.YouTube
        val extractor = service.getPlaylistExtractor(cleanUrl)
        extractor.fetchPage()
        val info = PlaylistInfo.getInfo(extractor)
        val id = playlistId(cleanUrl)
        val summary = YouTubePlaylistSummary(
            id = id,
            title = info.name,
            channelName = info.uploaderName.takeIf { it.isNotBlank() },
            thumbnailUrl = info.thumbnails.firstOrNull()?.url
                ?: info.relatedItems.firstOrNull()?.thumbnails?.firstOrNull()?.url,
            videoCount = info.streamCount.takeIf { it >= 0L },
            url = cleanUrl
        )
        YouTubePlaylistPage(
            playlist = summary,
            videos = info.relatedItems.mapNotNull(::toVideo).distinctBy { it.id },
            continuation = info.nextPage.toContinuation()
        )
    }

    suspend fun loadMorePlaylist(
        url: String,
        continuation: SearchContinuation
    ): YouTubePlaylistVideoPage = withContext(Dispatchers.IO) {
        val cleanUrl = requirePlaylistUrl(url)
        NewPipeRuntime.initialize()
        val page = PlaylistInfo.getMoreItems(
            ServiceList.YouTube,
            cleanUrl,
            Page(continuation.url, continuation.token)
        )
        YouTubePlaylistVideoPage(
            videos = page.items.mapNotNull(::toVideo).distinctBy { it.id },
            continuation = page.nextPage.toContinuation().takeUnless { it == continuation }
        )
    }

    private fun toVideo(item: StreamInfoItem): Video? {
        val url = item.url.takeIf { it.isNotBlank() } ?: return null
        val videoId = Regex(
            """(?:youtu\.be/|youtube\.com/(?:watch\?v=|shorts/|embed/))([A-Za-z0-9_-]{11})"""
        ).find(url)?.groupValues?.get(1) ?: return null
        val channelId = item.uploaderUrl
            ?.substringAfter("/channel/", "")
            ?.substringBefore("/")
            ?.takeIf { it.matches(Regex("UC[A-Za-z0-9_-]{20,}")) }
        return Video(
            id = videoId,
            title = item.name,
            channelId = channelId,
            channelName = item.uploaderName?.takeIf { it.isNotBlank() },
            thumbnailUrl = item.thumbnails.firstOrNull()?.url,
            durationSeconds = item.duration.takeIf { it >= 0L },
            publishedAtEpochMs = item.uploadDate?.instant?.toEpochMilli(),
            viewCount = item.viewCount.takeIf { it >= 0L },
            url = url
        )
    }

    private fun toChannelSummary(item: ChannelInfoItem): YouTubeChannelSummary? {
        val url = item.url.takeIf { it.isNotBlank() } ?: return null
        // Search results can expose canonical channel IDs, legacy /user/ URLs,
        // or modern @handle URLs. Resolve non-canonical URLs through NewPipe so
        // downstream RSS subscriptions always receive a real UC… channel ID.
        val channelId = Regex("""(?:youtube\.com/)?channel/(UC[A-Za-z0-9_-]{20,})""")
            .find(url)?.groupValues?.get(1)
            ?: runCatching { ChannelInfo.getInfo(ServiceList.YouTube, url).id }
                .getOrNull()
                ?.takeIf { it.matches(Regex("UC[A-Za-z0-9_-]{20,}")) }
            ?: return null
        return YouTubeChannelSummary(
            id = channelId,
            name = item.name,
            thumbnailUrl = item.thumbnails.firstOrNull()?.url,
            url = url,
            subscriberCount = item.subscriberCount.takeIf { it >= 0L },
            videoCount = item.streamCount.takeIf { it >= 0L },
            verified = item.isVerified
        )
    }

    private fun toPlaylistSummary(item: PlaylistInfoItem): YouTubePlaylistSummary? {
        val url = runCatching { requirePlaylistUrl(item.url) }.getOrNull() ?: return null
        return YouTubePlaylistSummary(
            id = playlistId(url),
            title = item.name,
            channelName = item.uploaderName.takeIf { it.isNotBlank() },
            thumbnailUrl = item.thumbnails.firstOrNull()?.url,
            videoCount = item.streamCount.takeIf { it >= 0L },
            url = url
        )
    }

    private fun requirePlaylistUrl(value: String): String {
        val uri = URI(value)
        require(uri.scheme.equals("https", ignoreCase = true)) { "Playlist URL must use HTTPS" }
        require(uri.host?.lowercase()?.let { it in setOf("youtube.com", "www.youtube.com", "m.youtube.com") } == true) {
            "Playlist URL must belong to YouTube"
        }
        require(uri.path == "/playlist" || uri.path == "/watch") {
            "URL is not a YouTube playlist"
        }
        require(!playlistIdOrNull(uri).isNullOrBlank()) { "Playlist URL has no list identifier" }
        return value
    }

    private fun playlistId(url: String): String =
        playlistIdOrNull(URI(url)) ?: error("Playlist URL has no list identifier")

    private fun playlistIdOrNull(uri: URI): String? {
        val raw = uri.rawQuery ?: return null
        val value = raw.split('&').firstOrNull { it.substringBefore('=') == "list" }
            ?.substringAfter('=', "")
            ?.takeIf { it.isNotBlank() } ?: return null
        return URLDecoder.decode(value, StandardCharsets.UTF_8.name())
            .takeIf { it.matches(Regex("[A-Za-z0-9_-]{10,}")) }
    }

    private fun Page?.toContinuation(): SearchContinuation? {
        val page = this ?: return null
        val url = page.url?.takeIf { it.isNotBlank() && it.length <= 16_384 } ?: return null
        val token = page.id?.takeIf { it.isNotBlank() && it.length <= 65_536 } ?: return null
        return SearchContinuation(url, token)
    }
}


internal fun channelTabLabel(filter: String): String = when (filter.trim().lowercase()) {
    "home" -> "Home"
    "videos" -> "Videos"
    "shorts" -> "Shorts"
    "streams", "live" -> "Live"
    "playlists" -> "Playlists"
    "community" -> "Community"
    "about" -> "About"
    else -> filter.trim().replace('-', ' ').replaceFirstChar { it.uppercase() }
}
