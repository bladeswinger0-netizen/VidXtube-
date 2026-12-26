package app.vidxtube.core.database

import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.Index
import androidx.room.ForeignKey
import androidx.room.PrimaryKey

/** Canonical YouTube identity only; never persist expiring media stream URLs. */
@Entity(tableName = "audio_library", indices = [Index("savedAt")])
data class AudioLibraryEntity(
    @PrimaryKey val videoId: String,
    val title: String,
    val artistName: String?,
    val artistId: String?,
    val artworkUrl: String?,
    val durationMs: Long?,
    val watchUrl: String,
    val savedAt: Long
)

/** Ordered, independently persisted Swarlyx queue. */
@Entity(tableName = "audio_queue", indices = [Index("queueOrder")])
data class AudioQueueEntity(
    @PrimaryKey val videoId: String,
    val title: String,
    val artistName: String?,
    val artistId: String?,
    val artworkUrl: String?,
    val durationMs: Long?,
    val watchUrl: String,
    val queueOrder: Int
)

/** Listening history is local to the device and separate from video history. */
@Entity(tableName = "audio_history", indices = [Index("playedAt")])
data class AudioHistoryEntity(
    @PrimaryKey val videoId: String,
    val title: String,
    val artistName: String?,
    val artworkUrl: String?,
    val durationMs: Long?,
    val watchUrl: String,
    val playedAt: Long,
    val playCount: Int = 1,
    val totalListeningMs: Long = 0L,
    val firstPlayedAt: Long = playedAt
)

/** Device-local lyrics cache. Stores provider text, never expiring stream URLs. */
@Entity(tableName = "lyrics_cache", indices = [Index("updatedAt")])
data class LyricsCacheEntity(
    @PrimaryKey val videoId: String,
    val trackName: String,
    val artistName: String,
    val rawLyrics: String,
    val provider: String,
    val isSynced: Boolean,
    val userOffsetMs: Long = 0L,
    val updatedAt: Long = System.currentTimeMillis()
)

/** A user-created, device-local audio playlist. */
@Entity(tableName = "audio_playlists", indices = [Index("createdAt")])
data class AudioPlaylistEntity(
    @PrimaryKey val playlistId: String,
    val name: String,
    val createdAt: Long
)

/** Track metadata is copied locally; playback always re-resolves the canonical watch URL. */
@Entity(
    tableName = "audio_playlist_tracks",
    primaryKeys = ["playlistId", "videoId"],
    foreignKeys = [ForeignKey(
        entity = AudioPlaylistEntity::class,
        parentColumns = ["playlistId"],
        childColumns = ["playlistId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index(value = ["playlistId", "sortOrder"], unique = true)]
)
data class AudioPlaylistTrackEntity(
    val playlistId: String,
    val videoId: String,
    val title: String,
    val artistName: String?,
    val artistId: String?,
    val artworkUrl: String?,
    val durationMs: Long?,
    val watchUrl: String,
    val sortOrder: Int
)

/** One searchable cached lyric line; the index is device-local and never uploaded. */
@Fts4
@Entity(tableName = "lyrics_line_fts")
data class LyricsLineFtsEntity(
    val videoId: String,
    val lineText: String
)

data class LyricsSearchResult(
    val videoId: String,
    val trackName: String,
    val artistName: String,
    val matchedLine: String
)
