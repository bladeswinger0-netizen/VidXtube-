package app.vidxtube.core.database

import androidx.room.Entity
import androidx.room.Index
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

/** Ordered, independently persisted Dhwyani queue. */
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
    val playedAt: Long
)
