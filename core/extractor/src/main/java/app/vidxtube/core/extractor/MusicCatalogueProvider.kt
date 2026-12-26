package app.vidxtube.core.extractor

import app.vidxtube.core.model.AudioArtistSearchPage
import app.vidxtube.core.model.AudioPlaylistSearchPage
import app.vidxtube.core.model.AudioSearchPage
import app.vidxtube.core.model.AudioTrack
import app.vidxtube.core.model.SearchContinuation

/** Provider-neutral Swarlyx catalogue contract. Stream URLs are resolved separately at playback time. */
interface MusicCatalogueProvider {
    val sourceId: String
    suspend fun searchSongs(query: String, continuation: SearchContinuation? = null): AudioSearchPage
    suspend fun searchArtists(query: String, continuation: SearchContinuation? = null): AudioArtistSearchPage
    suspend fun searchAlbums(query: String, continuation: SearchContinuation? = null): AudioPlaylistSearchPage
    suspend fun searchPlaylists(query: String, continuation: SearchContinuation? = null): AudioPlaylistSearchPage
    suspend fun loadArtistTracks(channelUrl: String, continuation: SearchContinuation? = null): AudioSearchPage
    suspend fun loadPlaylistTracks(url: String, continuation: SearchContinuation? = null): AudioSearchPage
    suspend fun loadRadioTracks(seed: AudioTrack, continuation: SearchContinuation? = null): AudioSearchPage
    suspend fun searchMusicVideos(query: String, continuation: SearchContinuation? = null): AudioSearchPage
}
