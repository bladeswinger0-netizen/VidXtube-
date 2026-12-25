package app.vidxtube.core.extractor

import app.vidxtube.core.model.AudioSearchPage
import app.vidxtube.core.model.AudioArtist
import app.vidxtube.core.model.AudioArtistSearchPage
import app.vidxtube.core.model.AudioPlaylist
import app.vidxtube.core.model.AudioPlaylistSearchPage
import app.vidxtube.core.model.AudioTrack
import app.vidxtube.core.model.SearchContinuation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.channel.ChannelInfoItem
import org.schabi.newpipe.extractor.channel.ChannelInfo
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabInfo
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import java.net.URI

/**
 * YouTube Music search adapter backed by NewPipeExtractor's dedicated
 * YoutubeMusicSearchExtractor (not the ordinary video search endpoint).
 *
 * Only canonical YouTube video IDs are retained. Expiring media URLs are
 * deliberately resolved at playback time and never persisted in the library.
 */
class YouTubeMusicRepository : MusicCatalogueProvider {

    override val sourceId: String = SOURCE_ID

    companion object {
        const val SOURCE_ID = "youtube_music"
    }

    override suspend fun searchSongs(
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

    override suspend fun searchArtists(
        query: String,
        continuation: SearchContinuation? = null
    ): AudioArtistSearchPage = withContext(Dispatchers.IO) {
        val page = fetchMusicPage(query, YoutubeSearchQueryHandlerFactory.MUSIC_ARTISTS, continuation)
        AudioArtistSearchPage(
            artists = page.items.asSequence()
                .filter { it.infoType == InfoItem.InfoType.CHANNEL }
                .filterIsInstance<ChannelInfoItem>()
                .mapNotNull(::toAudioArtist)
                .distinctBy(AudioArtist::id)
                .toList(),
            continuation = page.nextPage.toAudioContinuation()
                .takeUnless { continuation != null && it == continuation }
        )
    }

    override suspend fun searchAlbums(
        query: String,
        continuation: SearchContinuation? = null
    ): AudioPlaylistSearchPage = searchCollections(
        query, YoutubeSearchQueryHandlerFactory.MUSIC_ALBUMS, continuation
    )

    override suspend fun searchPlaylists(
        query: String,
        continuation: SearchContinuation? = null
    ): AudioPlaylistSearchPage = searchCollections(
        query, YoutubeSearchQueryHandlerFactory.MUSIC_PLAYLISTS, continuation
    )

    private suspend fun searchCollections(
        query: String,
        filter: String,
        continuation: SearchContinuation?
    ): AudioPlaylistSearchPage = withContext(Dispatchers.IO) {
        val page = fetchMusicPage(query, filter, continuation)
        AudioPlaylistSearchPage(
            playlists = page.items.asSequence()
                .filter { it.infoType == InfoItem.InfoType.PLAYLIST }
                .filterIsInstance<PlaylistInfoItem>()
                .mapNotNull(::toAudioPlaylist)
                .distinctBy(AudioPlaylist::id)
                .toList(),
            continuation = page.nextPage.toAudioContinuation()
                .takeUnless { continuation != null && it == continuation }
        )
    }

    private fun fetchMusicPage(
        query: String,
        filter: String,
        continuation: SearchContinuation?
    ): org.schabi.newpipe.extractor.ListExtractor.InfoItemsPage<InfoItem> {
        val cleanQuery = query.trim()
        require(cleanQuery.isNotEmpty()) { "Music search query cannot be empty" }
        NewPipeRuntime.initialize()
        val service = ServiceList.YouTube
        val handler = service.searchQHFactory.fromQuery(cleanQuery, listOf(filter), "")
        val extractor = service.getSearchExtractor(handler)
        return if (continuation == null) {
            extractor.fetchPage()
            extractor.initialPage
        } else {
            extractor.getPage(Page(continuation.url, continuation.token))
        }
    }

    private fun toAudioArtist(item: ChannelInfoItem): AudioArtist? {
        val url = item.url.takeIf { it.startsWith("https://") } ?: return null
        val uri = runCatching { URI(url) }.getOrNull() ?: return null
        if (uri.host?.lowercase() !in setOf("youtube.com", "www.youtube.com", "music.youtube.com")) return null
        val id = Regex("""(?:channel|browse)/(UC[A-Za-z0-9_-]{20,})""")
            .find(uri.path.orEmpty())?.groupValues?.get(1) ?: return null
        return AudioArtist(
            id = id,
            name = item.name.trim().takeIf(String::isNotEmpty) ?: return null,
            artworkUrl = item.thumbnails.firstOrNull()?.url?.takeIf { it.startsWith("https://") },
            channelUrl = "https://www.youtube.com/channel/$id"
        )
    }

    private fun toAudioPlaylist(item: PlaylistInfoItem): AudioPlaylist? {
        val rawUrl = item.url.takeIf { it.startsWith("https://") } ?: return null
        val uri = runCatching { URI(rawUrl) }.getOrNull() ?: return null
        if (uri.host?.lowercase() !in setOf("youtube.com", "www.youtube.com", "music.youtube.com")) return null
        val id = uri.rawQuery.orEmpty().split('&')
            .firstOrNull { it.substringBefore('=') == "list" }
            ?.substringAfter('=', "")
            ?.takeIf { it.matches(Regex("[A-Za-z0-9_-]{10,}")) } ?: return null
        return AudioPlaylist(
            id = id,
            title = item.name.trim().takeIf(String::isNotEmpty) ?: return null,
            creatorName = item.uploaderName?.trim()?.takeIf(String::isNotEmpty),
            artworkUrl = item.thumbnails.firstOrNull()?.url?.takeIf { it.startsWith("https://") },
            trackCount = item.streamCount.takeIf { it >= 0L }?.coerceAtMost(Int.MAX_VALUE.toLong())?.toInt(),
            sourceUrl = "https://www.youtube.com/playlist?list=$id"
        )
    }

    /**
     * Loads an artist's actual YouTube channel music catalogue. The channel's
     * music/video tab is resolved through NewPipe; continuation tokens remain
     * canonical extractor pages and are never confused with media stream URLs.
     */
    override suspend fun loadArtistTracks(
        channelUrl: String,
        continuation: SearchContinuation? = null
    ): AudioSearchPage = withContext(Dispatchers.IO) {
        val uri = URI(channelUrl)
        require(uri.scheme.equals("https", ignoreCase = true)) { "Artist URL must use HTTPS" }
        require(uri.host?.lowercase() in setOf("youtube.com", "www.youtube.com", "music.youtube.com")) {
            "Artist must belong to YouTube"
        }
        NewPipeRuntime.initialize()
        val service = ServiceList.YouTube
        val info = ChannelInfo.getInfo(service, channelUrl)
        val musicTab = info.tabs.firstOrNull { handler ->
            val filter = handler.contentFilters.joinToString(" ").lowercase()
            val path = handler.url.substringBefore('?').substringAfterLast('/').lowercase()
            filter.contains("video") || filter.contains("song") ||
                filter.contains("release") || path in setOf("videos", "songs", "releases", "singles")
        } ?: info.tabs.firstOrNull()
            ?: error("This artist has no public music catalogue.")
        val tabHandler = service.channelTabLHFactory.fromUrl(musicTab.url)
        val page = if (continuation == null) {
            val info = ChannelTabInfo.getInfo(service, tabHandler)
            AudioSearchPage(
                tracks = info.relatedItems.filterIsInstance<StreamInfoItem>()
                    .mapNotNull(::toAudioTrack).distinctBy(AudioTrack::videoId),
                continuation = info.nextPage.toAudioContinuation()
            )
        } else {
            val next = ChannelTabInfo.getMoreItems(
                service, tabHandler, Page(continuation.url, continuation.token)
            )
            AudioSearchPage(
                tracks = next.items.filterIsInstance<StreamInfoItem>()
                    .mapNotNull(::toAudioTrack).distinctBy(AudioTrack::videoId),
                continuation = next.nextPage.toAudioContinuation()
                    .takeUnless { it == continuation }
            )
        }
        page
    }

    override suspend fun loadPlaylistTracks(
        url: String,
        continuation: SearchContinuation? = null
    ): AudioSearchPage = withContext(Dispatchers.IO) {
        val uri = URI(url)
        require(uri.scheme.equals("https", ignoreCase = true)) { "Music playlist URL must use HTTPS" }
        require(uri.host?.lowercase() in setOf("youtube.com", "www.youtube.com", "music.youtube.com")) {
            "Music playlist must belong to YouTube"
        }
        require(uri.path == "/playlist" || uri.path == "/watch") { "URL is not a YouTube playlist" }
        require(uri.rawQuery.orEmpty().split('&').any {
            it.substringBefore('=') == "list" && it.substringAfter('=', "").isNotBlank()
        }) { "Music playlist URL has no list identifier" }
        NewPipeRuntime.initialize()
        val page = if (continuation == null) {
            val extractor = ServiceList.YouTube.getPlaylistExtractor(url)
            extractor.fetchPage()
            val info = PlaylistInfo.getInfo(extractor)
            AudioSearchPage(
                tracks = info.relatedItems.filterIsInstance<StreamInfoItem>()
                    .mapNotNull(::toAudioTrack).distinctBy(AudioTrack::videoId),
                continuation = info.nextPage.toAudioContinuation()
            )
        } else {
            val next = PlaylistInfo.getMoreItems(
                ServiceList.YouTube, url, Page(continuation.url, continuation.token)
            )
            AudioSearchPage(
                tracks = next.items.filterIsInstance<StreamInfoItem>()
                    .mapNotNull(::toAudioTrack).distinctBy(AudioTrack::videoId),
                continuation = next.nextPage.toAudioContinuation()
                    .takeUnless { it == continuation }
            )
        }
        page
    }

    /**
     * Resolves YouTube Music's seed-based radio mix (RDAMVM), rather than
     * searching for title/uploader variants. This lets YouTube Music provide
     * its own taste/genre-related candidates for the selected seed track.
     */
    override suspend fun loadRadioTracks(
        seed: AudioTrack,
        continuation: SearchContinuation? = null
    ): AudioSearchPage = withContext(Dispatchers.IO) {
        NewPipeRuntime.initialize()
        val url = "https://music.youtube.com/watch?v=${seed.videoId}&list=RDAMVM${seed.videoId}"
        val page = if (continuation == null) {
            val extractor = ServiceList.YouTube.getPlaylistExtractor(url)
            extractor.fetchPage()
            val info = PlaylistInfo.getInfo(extractor)
            AudioSearchPage(
                tracks = info.relatedItems.filterIsInstance<StreamInfoItem>()
                    .mapNotNull(::toAudioTrack).distinctBy(AudioTrack::videoId),
                continuation = info.nextPage.toAudioContinuation()
            )
        } else {
            val next = PlaylistInfo.getMoreItems(
                ServiceList.YouTube, url, Page(continuation.url, continuation.token)
            )
            AudioSearchPage(
                tracks = next.items.filterIsInstance<StreamInfoItem>()
                    .mapNotNull(::toAudioTrack).distinctBy(AudioTrack::videoId),
                continuation = next.nextPage.toAudioContinuation()
                    .takeUnless { it == continuation }
            )
        }
        page
    }

    override suspend fun searchMusicVideos(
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
