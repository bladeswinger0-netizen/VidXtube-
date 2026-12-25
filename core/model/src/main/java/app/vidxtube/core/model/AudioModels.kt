package app.vidxtube.core.model

/**
 * A real YouTube audio item. The canonical video ID/URL remains the source of
 * truth so expired media URLs can be resolved again instead of persisted.
 */
data class AudioTrack(
    val videoId: String,
    val title: String,
    val artistName: String?,
    val artistId: String?,
    val artworkUrl: String?,
    val durationMs: Long?,
    val watchUrl: String
) {
    init {
        require(videoId.isNotBlank()) { "Audio track videoId cannot be blank" }
        require(title.isNotBlank()) { "Audio track title cannot be blank" }
        require(watchUrl.startsWith("https://")) { "Audio track must use an HTTPS YouTube URL" }
        require(durationMs == null || durationMs >= 0L) { "Audio duration cannot be negative" }
    }
}

data class AudioArtist(
    val id: String,
    val name: String,
    val artworkUrl: String?,
    val channelUrl: String
)

data class AudioPlaylist(
    val id: String,
    val title: String,
    val creatorName: String?,
    val artworkUrl: String?,
    val trackCount: Int?,
    val sourceUrl: String
)

data class AudioSearchPage(
    val tracks: List<AudioTrack>,
    val continuation: SearchContinuation?
)

enum class AudioRepeatMode {
    OFF,
    ALL,
    ONE
}

/** Persistable queue identity; stream URLs are intentionally never stored here. */
data class AudioQueueSnapshot(
    val tracks: List<AudioTrack>,
    val currentIndex: Int,
    val shuffleEnabled: Boolean = false,
    val repeatMode: AudioRepeatMode = AudioRepeatMode.OFF
) {
    init {
        require(currentIndex in tracks.indices || tracks.isEmpty() && currentIndex == -1) {
            "Current index must identify a queue item, or be -1 for an empty queue"
        }
        require(tracks.map(AudioTrack::videoId).distinct().size == tracks.size) {
            "Audio queue cannot contain duplicate video IDs"
        }
    }
}

data class AudioArtistSearchPage(
    val artists: List<AudioArtist>,
    val continuation: SearchContinuation?
)

data class AudioPlaylistSearchPage(
    val playlists: List<AudioPlaylist>,
    val continuation: SearchContinuation?
)
