package app.vidxtube.core.extractor

import app.vidxtube.core.model.AudioTrack
import app.vidxtube.core.model.SearchContinuation

/**
 * Single provider-neutral entry point for Swarlyx catalogue operations.
 * The initial production configuration is YouTube Music only; this facade
 * does not imply unsupported providers or automatic cross-provider fallback.
 */
class MusicSourceGateway(private val catalogue: MusicCatalogueProvider) : MusicCatalogueProvider {
    override val sourceId: String get() = catalogue.sourceId
    override suspend fun searchSongs(query: String, continuation: SearchContinuation?) = catalogue.searchSongs(query, continuation)
    override suspend fun searchArtists(query: String, continuation: SearchContinuation?) = catalogue.searchArtists(query, continuation)
    override suspend fun searchAlbums(query: String, continuation: SearchContinuation?) = catalogue.searchAlbums(query, continuation)
    override suspend fun searchPlaylists(query: String, continuation: SearchContinuation?) = catalogue.searchPlaylists(query, continuation)
    override suspend fun loadArtistTracks(channelUrl: String, continuation: SearchContinuation?) = catalogue.loadArtistTracks(channelUrl, continuation)
    override suspend fun loadPlaylistTracks(url: String, continuation: SearchContinuation?) = catalogue.loadPlaylistTracks(url, continuation)
    override suspend fun loadRadioTracks(seed: AudioTrack, continuation: SearchContinuation?) = catalogue.loadRadioTracks(seed, continuation)
    override suspend fun searchMusicVideos(query: String, continuation: SearchContinuation?) = catalogue.searchMusicVideos(query, continuation)
}
