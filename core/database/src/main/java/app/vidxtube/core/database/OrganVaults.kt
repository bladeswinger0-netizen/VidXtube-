package app.vidxtube.core.database

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

/**
 * Independent persistence boundaries for the two media organs.
 *
 * The legacy VidXtubeDatabase remains available while migration is designed
 * and verified separately. Opening these stores never mutates or deletes it.
 */
@Database(
    entities = [
        SubscriptionEntity::class, FeedItemEntity::class, WatchHistoryEntity::class,
        PlaylistEntity::class, PlaylistVideoEntity::class, SavedVideoEntity::class,
        QueueItemEntity::class, BhavishyaPreferenceEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class VidxlyVault : RoomDatabase() {
    abstract fun dao(): VidxlyVaultDao
}

@Dao
interface VidxlyVaultDao {
    @Query("SELECT * FROM watch_history ORDER BY watchedAt DESC LIMIT :limit")
    fun observeHistory(limit: Int = 100): Flow<List<WatchHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun recordHistory(item: WatchHistoryEntity)

    @Query("SELECT * FROM saved_videos ORDER BY savedAt DESC")
    fun observeSavedVideos(): Flow<List<SavedVideoEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveVideo(item: SavedVideoEntity)

    @Query("SELECT * FROM playback_queue ORDER BY queueOrder ASC")
    suspend fun getPlaybackQueue(): List<QueueItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun savePlaybackQueue(items: List<QueueItemEntity>)

    @Query("DELETE FROM playback_queue")
    suspend fun clearPlaybackQueue()
}

@Database(
    entities = [
        AudioLibraryEntity::class, AudioQueueEntity::class, AudioHistoryEntity::class,
        AudioPlaylistEntity::class, AudioPlaylistTrackEntity::class, LyricsCacheEntity::class,
        LyricsLineFtsEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class SwarlyxVault : RoomDatabase() {
    abstract fun dao(): SwarlyxVaultDao
}

@Dao
interface SwarlyxVaultDao {
    @Query("SELECT * FROM audio_library ORDER BY savedAt DESC")
    fun observeLibrary(): Flow<List<AudioLibraryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveTrack(item: AudioLibraryEntity)

    @Query("SELECT * FROM audio_queue ORDER BY queueOrder ASC")
    fun observeQueue(): Flow<List<AudioQueueEntity>>

    @Transaction
    suspend fun replaceQueue(items: List<AudioQueueEntity>) {
        clearQueue()
        if (items.isNotEmpty()) insertQueue(items)
    }

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertQueue(items: List<AudioQueueEntity>)

    @Query("DELETE FROM audio_queue")
    suspend fun clearQueue()

    @Query("SELECT * FROM audio_history ORDER BY playedAt DESC LIMIT :limit")
    fun observeHistory(limit: Int = 100): Flow<List<AudioHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun recordHistory(item: AudioHistoryEntity)

    @Query("SELECT * FROM lyrics_cache WHERE videoId = :videoId LIMIT 1")
    suspend fun getLyrics(videoId: String): LyricsCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveLyrics(item: LyricsCacheEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun importLibrary(items: List<AudioLibraryEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun importHistory(items: List<AudioHistoryEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun importLyrics(items: List<LyricsCacheEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun importPlaylists(items: List<AudioPlaylistEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun importPlaylistTracks(items: List<AudioPlaylistTrackEntity>)

    @Query("DELETE FROM lyrics_line_fts")
    suspend fun clearLyricsIndex()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun importLyricsIndex(items: List<LyricsLineFtsEntity>)
}

/** Handles retained by the application for the process lifetime. */
data class OrganVaultHandles(
    val vidxly: VidxlyVault,
    val swarlyx: SwarlyxVault
)

object OrganVaultFactory {
    fun open(context: Context): OrganVaultHandles {
        val appContext = context.applicationContext
        return OrganVaultHandles(
            vidxly = Room.databaseBuilder(
                appContext, VidxlyVault::class.java, "vidxly-vault.db"
            ).build(),
            swarlyx = Room.databaseBuilder(
                appContext, SwarlyxVault::class.java, "swarlyx-vault.db"
            ).build()
        )
    }
}
