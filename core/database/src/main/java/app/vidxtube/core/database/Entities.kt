package app.vidxtube.core.database

import androidx.room.Entity
import androidx.room.ColumnInfo
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "subscriptions")
data class SubscriptionEntity(
    @PrimaryKey val channelId: String,
    val channelName: String,
    val rssUrl: String,
    val groupTag: String? = null,
    val subscribedAt: Long
)

@Entity(tableName = "feed_items", indices = [Index("channelId"), Index("publishedAt")])
data class FeedItemEntity(
    @PrimaryKey val videoId: String,
    val channelId: String,
    val title: String,
    val thumbnailUrl: String?,
    val publishedAt: Long?,
    val videoUrl: String
)

@Entity(tableName = "watch_history", indices = [Index("watchedAt")])
data class WatchHistoryEntity(
    @PrimaryKey val videoId: String,
    val title: String,
    val channelName: String?,
    val thumbnailUrl: String?,
    val resumePositionMs: Long,
    val durationMs: Long?,
    val watchedAt: Long
)

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey val playlistId: String,
    val title: String,
    val createdAt: Long
)

@Entity(tableName = "playlist_videos", primaryKeys = ["playlistId", "videoId"], indices = [Index("videoId")])
data class PlaylistVideoEntity(
    val playlistId: String,
    val videoId: String,
    val sortOrder: Int,
    @ColumnInfo(defaultValue = "''") val title: String = "",
    @ColumnInfo(defaultValue = "''") val videoUrl: String = "",
    val thumbnailUrl: String? = null,
    val channelName: String? = null,
    val durationSeconds: Long? = null
)

@Entity(tableName = "saved_videos")
data class SavedVideoEntity(
    @PrimaryKey val videoId: String,
    val title: String,
    val videoUrl: String,
    val savedAt: Long
)

@Entity(tableName = "playback_queue", indices = [Index("queueOrder")])
data class QueueItemEntity(
    @PrimaryKey val videoId: String,
    val title: String,
    val channelId: String?,
    val channelName: String?,
    val thumbnailUrl: String?,
    val durationSeconds: Long?,
    val videoUrl: String,
    val queueOrder: Int
)


/**
 * Explicit, device-local feedback for Bhavishya. No playback duration,
 * impression, search, or stream data is recorded.
 */
@Entity(
    tableName = "bhavishya_preferences",
    primaryKeys = ["domain", "contentId"],
    indices = [Index(value = ["domain", "creatorId"]), Index("updatedAt")]
)
data class BhavishyaPreferenceEntity(
    val domain: String,
    val contentId: String,
    val creatorId: String?,
    /** +1 means "more like this"; -1 means "less like this". */
    val feedback: Int,
    val updatedAt: Long
)
