package app.vidxtube.core.database

import android.content.Context
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

@Entity(tableName = "vidxly_migration_state")
data class VidxlyMigrationStateEntity(
    @androidx.room.PrimaryKey val migrationId: String,
    val completedAt: Long
)

@Entity(tableName = "swarlyx_migration_state")
data class SwarlyxMigrationStateEntity(
    @androidx.room.PrimaryKey val migrationId: String,
    val completedAt: Long
)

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
        QueueItemEntity::class, BhavishyaPreferenceEntity::class,
        VidxlyMigrationStateEntity::class
    ],
    version = 2,
    exportSchema = true
)
abstract class VidxlyVault : RoomDatabase() {
    abstract fun dao(): VidxlyVaultDao
}

@Dao
interface VidxlyVaultDao {
    @Query("SELECT EXISTS(SELECT 1 FROM vidxly_migration_state WHERE migrationId = :migrationId)")
    suspend fun isMigrationComplete(migrationId: String): Boolean

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun markMigrationComplete(state: VidxlyMigrationStateEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun importSubscriptions(items: List<SubscriptionEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun importFeedItems(items: List<FeedItemEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun importHistory(items: List<WatchHistoryEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun importPlaylists(items: List<PlaylistEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun importPlaylistVideos(items: List<PlaylistVideoEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun importSavedVideos(items: List<SavedVideoEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun importQueue(items: List<QueueItemEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun importBhavishyaPreferences(items: List<BhavishyaPreferenceEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveSubscription(item: SubscriptionEntity)
    @Query("DELETE FROM subscriptions WHERE channelId = :channelId")
    suspend fun removeSubscription(channelId: String)
    @Query("DELETE FROM feed_items WHERE channelId = :channelId")
    suspend fun removeChannelFeed(channelId: String)
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun cacheFeed(items: List<FeedItemEntity>)
    @Query("SELECT * FROM watch_history WHERE videoId = :videoId LIMIT 1")
    suspend fun getHistoryItem(videoId: String): WatchHistoryEntity?
    @Query("DELETE FROM watch_history WHERE videoId = :videoId")
    suspend fun deleteHistoryItem(videoId: String)
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun createPlaylist(item: PlaylistEntity)
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addToPlaylist(item: PlaylistVideoEntity)
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addToPlaylistIfAbsent(item: PlaylistVideoEntity): Long
    @Query("SELECT COUNT(*) FROM playlist_videos WHERE playlistId = :playlistId")
    suspend fun playlistVideoCount(playlistId: String): Int
    @Query("DELETE FROM playlist_videos WHERE playlistId = :playlistId AND videoId = :videoId")
    suspend fun removePlaylistVideo(playlistId: String, videoId: String)
    @Query("DELETE FROM playlist_videos WHERE playlistId = :playlistId")
    suspend fun clearPlaylistVideos(playlistId: String)
    @Query("DELETE FROM playlists WHERE playlistId = :playlistId")
    suspend fun removePlaylist(playlistId: String)
    @Query("DELETE FROM saved_videos WHERE videoId = :videoId")
    suspend fun removeSavedVideo(videoId: String)
    @Query("SELECT * FROM subscriptions") suspend fun snapshotSubscriptions(): List<SubscriptionEntity>
    @Query("SELECT * FROM feed_items") suspend fun snapshotFeedItems(): List<FeedItemEntity>
    @Query("SELECT * FROM watch_history") suspend fun snapshotHistory(): List<WatchHistoryEntity>
    @Query("SELECT * FROM playlists") suspend fun snapshotPlaylists(): List<PlaylistEntity>
    @Query("SELECT * FROM playlist_videos") suspend fun snapshotPlaylistVideos(): List<PlaylistVideoEntity>
    @Query("SELECT * FROM saved_videos") suspend fun snapshotSavedVideos(): List<SavedVideoEntity>
    @Query("SELECT * FROM playback_queue") suspend fun snapshotQueue(): List<QueueItemEntity>
    @Query("SELECT * FROM bhavishya_preferences") suspend fun snapshotBhavishyaPreferences(): List<BhavishyaPreferenceEntity>

    @Query("SELECT * FROM bhavishya_preferences WHERE domain = :domain ORDER BY updatedAt DESC")
    fun observeBhavishyaPreferences(domain: String): Flow<List<BhavishyaPreferenceEntity>>

    @Query("SELECT * FROM subscriptions ORDER BY channelName COLLATE NOCASE")
    fun observeSubscriptions(): Flow<List<SubscriptionEntity>>

    @Query("SELECT * FROM feed_items ORDER BY publishedAt DESC LIMIT :limit")
    fun observeFeed(limit: Int = 100): Flow<List<FeedItemEntity>>

    @Query("SELECT * FROM playlists ORDER BY createdAt DESC")
    fun observePlaylists(): Flow<List<PlaylistEntity>>

    @Query("SELECT * FROM playlist_videos WHERE playlistId = :playlistId ORDER BY sortOrder ASC")
    fun observePlaylistVideos(playlistId: String): Flow<List<PlaylistVideoEntity>>

    @Query("SELECT * FROM watch_history ORDER BY watchedAt DESC LIMIT :limit")
    fun observeHistory(limit: Int = 100): Flow<List<WatchHistoryEntity>>
    @Query("DELETE FROM watch_history")
    suspend fun clearHistory()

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
    @Transaction
    suspend fun replacePlaybackQueue(items: List<QueueItemEntity>) {
        clearPlaybackQueue()
        if (items.isNotEmpty()) savePlaybackQueue(items)
    }
    @Transaction
    suspend fun createPlaylistWithVideo(playlist: PlaylistEntity, video: PlaylistVideoEntity): Long {
        createPlaylist(playlist)
        return addToPlaylistIfAbsent(video.copy(playlistId = playlist.playlistId))
    }
}

@Database(
    entities = [
        AudioLibraryEntity::class, AudioQueueEntity::class, AudioHistoryEntity::class,
        AudioPlaylistEntity::class, AudioPlaylistTrackEntity::class, LyricsCacheEntity::class,
        LyricsLineFtsEntity::class, SwarlyxMigrationStateEntity::class
    ],
    version = 2,
    exportSchema = true
)
abstract class SwarlyxVault : RoomDatabase() {
    abstract fun dao(): SwarlyxVaultDao
}

@Dao
interface SwarlyxVaultDao {
    @Query("SELECT EXISTS(SELECT 1 FROM swarlyx_migration_state WHERE migrationId = :migrationId)")
    suspend fun isMigrationComplete(migrationId: String): Boolean

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun markMigrationComplete(state: SwarlyxMigrationStateEntity): Long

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
    @Query("SELECT * FROM audio_library") suspend fun snapshotLibrary(): List<AudioLibraryEntity>
    @Query("SELECT * FROM audio_queue") suspend fun snapshotAudioQueue(): List<AudioQueueEntity>
    @Query("SELECT * FROM audio_history") suspend fun snapshotAudioHistory(): List<AudioHistoryEntity>
    @Query("SELECT * FROM lyrics_cache") suspend fun snapshotLyrics(): List<LyricsCacheEntity>
    @Query("SELECT * FROM audio_playlists") suspend fun snapshotAudioPlaylists(): List<AudioPlaylistEntity>
    @Query("SELECT * FROM audio_playlist_tracks") suspend fun snapshotAudioPlaylistTracks(): List<AudioPlaylistTrackEntity>
    @Query("SELECT * FROM lyrics_line_fts") suspend fun snapshotLyricsIndex(): List<LyricsLineFtsEntity>


    @Query("SELECT * FROM audio_library ORDER BY savedAt DESC")
    fun observeAudioLibrary(): Flow<List<AudioLibraryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveAudioTrack(item: AudioLibraryEntity)

    @Query("SELECT * FROM audio_queue ORDER BY queueOrder ASC")
    fun observeAudioQueue(): Flow<List<AudioQueueEntity>>

    @Transaction
    suspend fun replaceAudioQueue(items: List<AudioQueueEntity>) {
        clearQueue()
        if (items.isNotEmpty()) insertQueue(items)
    }

    @Query("SELECT * FROM audio_history ORDER BY playedAt DESC LIMIT :limit")
    fun observeAudioHistory(limit: Int = 100): Flow<List<AudioHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun recordAudioHistory(item: AudioHistoryEntity)

    @Query("SELECT * FROM lyrics_cache WHERE videoId = :videoId LIMIT 1")
    suspend fun getLyricsCache(videoId: String): LyricsCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveLyricsCache(item: LyricsCacheEntity)

    @Query("SELECT * FROM audio_library WHERE videoId = :videoId LIMIT 1")
    suspend fun getAudioTrack(videoId: String): AudioLibraryEntity?

    @Query("DELETE FROM audio_library WHERE videoId = :videoId")
    suspend fun removeAudioTrack(videoId: String)

    @Query("SELECT * FROM audio_queue ORDER BY queueOrder ASC")
    suspend fun getAudioQueue(): List<AudioQueueEntity>

    @Query("DELETE FROM audio_history")
    suspend fun clearAudioHistory()

    @Query("UPDATE lyrics_cache SET userOffsetMs = :offsetMs WHERE videoId = :videoId")
    suspend fun updateLyricsOffset(videoId: String, offsetMs: Long)

    @Query("DELETE FROM lyrics_line_fts WHERE videoId = :videoId")
    suspend fun clearLyricsSearchLines(videoId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLyricsSearchLines(lines: List<LyricsLineFtsEntity>)

    @Transaction
    suspend fun replaceLyricsSearchLines(videoId: String, lines: List<String>) {
        clearLyricsSearchLines(videoId)
        val indexed = lines.map(String::trim).filter(String::isNotBlank)
            .distinct().map { LyricsLineFtsEntity(videoId, it) }
        if (indexed.isNotEmpty()) insertLyricsSearchLines(indexed)
    }

    @Query("""
        SELECT DISTINCT lyrics_cache.videoId, lyrics_cache.trackName, lyrics_cache.artistName,
            lyrics_line_fts.lineText AS matchedLine
        FROM lyrics_cache
        INNER JOIN lyrics_line_fts ON lyrics_cache.videoId = lyrics_line_fts.videoId
        WHERE lyrics_line_fts MATCH :matchQuery
        GROUP BY lyrics_cache.videoId
        ORDER BY lyrics_cache.updatedAt DESC
        LIMIT :limit
    """)
    suspend fun searchCachedLyrics(matchQuery: String, limit: Int = 50): List<LyricsSearchResult>

    @Query("SELECT * FROM audio_playlists ORDER BY createdAt DESC")
    fun observeAudioPlaylists(): Flow<List<AudioPlaylistEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun createAudioPlaylist(playlist: AudioPlaylistEntity)

    @Transaction
    suspend fun createAudioPlaylistWithTrack(
        playlist: AudioPlaylistEntity,
        track: AudioPlaylistTrackEntity
    ): Long {
        createAudioPlaylist(playlist)
        return addAudioPlaylistTrack(track.copy(playlistId = playlist.playlistId, sortOrder = 0))
    }

    @Query("DELETE FROM audio_playlists WHERE playlistId = :playlistId")
    suspend fun deleteAudioPlaylist(playlistId: String)

    @Query("SELECT * FROM audio_playlist_tracks WHERE playlistId = :playlistId ORDER BY sortOrder ASC")
    fun observeAudioPlaylistTracks(playlistId: String): Flow<List<AudioPlaylistTrackEntity>>

    @Query("SELECT COALESCE(MAX(sortOrder), -1) + 1 FROM audio_playlist_tracks WHERE playlistId = :playlistId")
    suspend fun nextAudioPlaylistSortOrder(playlistId: String): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addAudioPlaylistTrack(track: AudioPlaylistTrackEntity): Long

    @Transaction
    suspend fun addAudioPlaylistTrackToEnd(track: AudioPlaylistTrackEntity): Long {
        val nextOrder = nextAudioPlaylistSortOrder(track.playlistId)
        return addAudioPlaylistTrack(track.copy(sortOrder = nextOrder))
    }

    @Query("DELETE FROM audio_playlist_tracks WHERE playlistId = :playlistId AND videoId = :videoId")
    suspend fun removeAudioPlaylistTrack(playlistId: String, videoId: String)

    @Query("DELETE FROM audio_playlist_tracks WHERE playlistId = :playlistId")
    suspend fun clearAudioPlaylistTracks(playlistId: String)
}

object VidxlyVaultMigrations {
    val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(database: SupportSQLiteDatabase) {
            database.execSQL(
                "CREATE TABLE IF NOT EXISTS `vidxly_migration_state` " +
                    "(`migrationId` TEXT NOT NULL, `completedAt` INTEGER NOT NULL, " +
                    "PRIMARY KEY(`migrationId`))"
            )
        }
    }
}

object SwarlyxVaultMigrations {
    val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(database: SupportSQLiteDatabase) {
            database.execSQL(
                "CREATE TABLE IF NOT EXISTS `swarlyx_migration_state` " +
                    "(`migrationId` TEXT NOT NULL, `completedAt` INTEGER NOT NULL, " +
                    "PRIMARY KEY(`migrationId`))"
            )
        }
    }
}

/** Handles retained by the application for the process lifetime. */
class OrganVaultHandles internal constructor(
    @VidxScope val vidxly: VidxlyVaultDao,
    @SwarlyxScope val swarlyx: SwarlyxVaultDao,
    internal val vidxlyDatabase: VidxlyVault,
    internal val swarlyxDatabase: SwarlyxVault
) {
    fun close() {
        vidxlyDatabase.close()
        swarlyxDatabase.close()
    }
}

object OrganVaultFactory {
    private const val STARTUP_PROBE = "__srot_vault_startup_probe__"

    fun open(context: Context): OrganVaultHandles {
        val app = context.applicationContext
        listOf(VaultId.VIDXLY, VaultId.SWARLYX).forEach { vault ->
            DatabaseRecovery.requireNoUnresolvedRecovery(app, vault.databaseName)
            val file = app.getDatabasePath(vault.databaseName)
            check(!file.exists() || FileHeader.isSqlCipher(file)) {
                "The ${vault.name} database is plaintext or unrecognized. It has not been modified; recovery is required."
            }
        }
        val vidxlyDatabase = Room.databaseBuilder(
            app, VidxlyVault::class.java, VaultId.VIDXLY.databaseName
        ).openHelperFactory(SqlCipherRoomSupport.openHelperFactory(app, VaultId.VIDXLY))
            .addMigrations(VidxlyVaultMigrations.MIGRATION_1_2).build()
        val swarlyxDatabase = Room.databaseBuilder(
            app, SwarlyxVault::class.java, VaultId.SWARLYX.databaseName
        ).openHelperFactory(SqlCipherRoomSupport.openHelperFactory(app, VaultId.SWARLYX))
            .addMigrations(SwarlyxVaultMigrations.MIGRATION_1_2).build()
        val handles = OrganVaultHandles(
            vidxly = vidxlyDatabase.dao(),
            swarlyx = swarlyxDatabase.dao(),
            vidxlyDatabase = vidxlyDatabase,
            swarlyxDatabase = swarlyxDatabase
        )
        try {
            // Force a minimal authenticated read before Compose starts observing
            // the vaults. A corrupt ciphertext file is quarantined, never reset.
            runBlocking(Dispatchers.IO) {
                handles.vidxly.isMigrationComplete(STARTUP_PROBE)
            }
        } catch (failure: Throwable) {
            handles.close()
            if (!DatabaseRecovery.isCorruptionFailure(failure)) throw failure
            val receipt = DatabaseRecovery.quarantine(
                app, VaultId.VIDXLY.databaseName, "Encrypted Vidxly vault failed startup integrity probe"
            )
            android.util.Log.e(
                "VidXtubeDatabase",
                "Corrupt Vidxly vault preserved at ${receipt.recoveryDirectory.absolutePath}",
                failure
            )
            throw IllegalStateException(
                "Encrypted Vidxly vault corruption was preserved in recovery quarantine. " +
                    "Automatic empty-vault recreation is blocked to prevent silent data loss.", failure
            )
        }
        try {
            runBlocking(Dispatchers.IO) {
                handles.swarlyx.isMigrationComplete(STARTUP_PROBE)
            }
        } catch (failure: Throwable) {
            handles.close()
            if (!DatabaseRecovery.isCorruptionFailure(failure)) throw failure
            val receipt = DatabaseRecovery.quarantine(
                app, VaultId.SWARLYX.databaseName, "Encrypted Swarlyx vault failed startup integrity probe"
            )
            android.util.Log.e(
                "VidXtubeDatabase",
                "Corrupt Swarlyx vault preserved at ${receipt.recoveryDirectory.absolutePath}",
                failure
            )
            throw IllegalStateException(
                "Encrypted Swarlyx vault corruption was preserved in recovery quarantine. " +
                    "Automatic empty-vault recreation is blocked to prevent silent data loss.", failure
            )
        }
        return handles
    }
}
