package app.vidxtube

import android.content.Context
import app.vidxtube.core.extractor.MusicCatalogueProvider
import app.vidxtube.core.extractor.YouTubeMusicRepository
import app.vidxtube.core.model.AudioArtistSearchPage
import app.vidxtube.core.model.AudioPlaylistSearchPage
import app.vidxtube.core.model.AudioSearchPage
import app.vidxtube.core.model.AudioTrack
import app.vidxtube.core.model.SearchContinuation
import org.json.JSONObject

/**
 * Python-backed YouTube Music catalogue with NewPipe fallback.
 * Only metadata and radio candidates cross the bridge; media streams are always
 * resolved by the dedicated Kotlin extractor stack at playback time.
 */
class PythonMusicCatalogueProvider(context: Context) : MusicCatalogueProvider {
    private val python = SwarlyxIntelligence(context)
    private val fallback = YouTubeMusicRepository()

    override val sourceId: String = "youtube_music_hybrid"

    override suspend fun searchSongs(query: String, continuation: SearchContinuation?): AudioSearchPage {
        if (continuation != null) return fallback.searchSongs(query, continuation)
        val result = python.searchMusicSongs(query)?.let(::parseTracks)
        return result?.takeIf { it.isNotEmpty() }?.let { AudioSearchPage(it, null) }
            ?: fallback.searchSongs(query, null)
    }

    override suspend fun loadRadioTracks(seed: AudioTrack, continuation: SearchContinuation?): AudioSearchPage {
        if (continuation != null) return fallback.loadRadioTracks(seed, continuation)
        val result = python.loadRadioTracks(seed.videoId)?.let(::parseTracks)
        return result?.takeIf { it.isNotEmpty() }?.let { AudioSearchPage(it, null) }
            ?: fallback.loadRadioTracks(seed, null)
    }

    override suspend fun searchArtists(query: String, continuation: SearchContinuation?) =
        fallback.searchArtists(query, continuation)

    override suspend fun searchAlbums(query: String, continuation: SearchContinuation?) =
        fallback.searchAlbums(query, continuation)

    override suspend fun searchPlaylists(query: String, continuation: SearchContinuation?) =
        fallback.searchPlaylists(query, continuation)

    override suspend fun loadArtistTracks(channelUrl: String, continuation: SearchContinuation?) =
        fallback.loadArtistTracks(channelUrl, continuation)

    override suspend fun loadPlaylistTracks(url: String, continuation: SearchContinuation?) =
        fallback.loadPlaylistTracks(url, continuation)

    override suspend fun searchMusicVideos(query: String, continuation: SearchContinuation?) =
        fallback.searchMusicVideos(query, continuation)

    private fun parseTracks(raw: String): List<AudioTrack> = runCatching {
        val array = JSONObject(raw).optJSONArray("tracks") ?: return@runCatching emptyList()
        buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val id = item.optString("video_id").takeIf { it.matches(Regex("[A-Za-z0-9_-]{11}")) } ?: continue
                val title = item.optString("title").takeIf { it.isNotBlank() } ?: continue
                fun optional(name: String): String? =
                    item.opt(name)?.takeIf { it != JSONObject.NULL }?.toString()?.takeIf(String::isNotBlank)
                add(AudioTrack(
                    videoId = id,
                    title = title,
                    artistName = optional("artist_name"),
                    artistId = optional("artist_id"),
                    artworkUrl = optional("artwork_url")?.takeIf { it.startsWith("https://") },
                    durationMs = item.optLong("duration_ms", -1L).takeIf { it >= 0L },
                    watchUrl = "https://www.youtube.com/watch?v=$id"
                ))
            }
        }.distinctBy(AudioTrack::videoId)
    }.getOrDefault(emptyList())
}
