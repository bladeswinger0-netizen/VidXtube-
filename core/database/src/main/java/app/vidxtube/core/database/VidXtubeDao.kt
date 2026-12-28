package app.vidxtube.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface VidXtubeDao {
    @Query("SELECT * FROM bhavishya_preferences WHERE domain = :domain ORDER BY updatedAt DESC")
    fun observeBhavishyaPreferences(domain: String): Flow<List<BhavishyaPreferenceEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveBhavishyaPreference(item: BhavishyaPreferenceEntity)

    @Query("DELETE FROM bhavishya_preferences WHERE domain = :domain AND contentId = :contentId")
    suspend fun removeBhavishyaPreference(domain: String, contentId: String)

    @Query("DELETE FROM bhavishya_preferences")
    suspend fun clearBhavishyaPreferences()

    @Query("SELECT * FROM subscriptions ORDER BY channelName COLLATE NOCASE")
    fun observeSubscriptions(): Flow<List<SubscriptionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveSubscription(item: SubscriptionEntity)

    @Query("DELETE FROM subscriptions WHERE channelId = :channelId")
    suspend fun removeSubscription(channelId: String)

    @Query("DELETE FROM feed_items WHERE channelId = :channelId")
    suspend fun removeChannelFeed(channelId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun cacheFeed(items: List<FeedItemEntity>)

    @Query("SELECT * FROM feed_items ORDER BY publishedAt DESC LIMIT :limit")
    fun observeFeed(limit: Int = 100): Flow<List<FeedItemEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun recordHistory(item: WatchHistoryEntity)

    @Query("SELECT * FROM watch_history ORDER BY watchedAt DESC LIMIT :limit")
    fun observeHistory(limit: Int = 100): Flow<List<WatchHistoryEntity>>

    @Query("SELECT * FROM watch_history WHERE videoId = :videoId LIMIT 1")
    suspend fun getHistoryItem(videoId: String): WatchHistoryEntity?

    @Query("DELETE FROM watch_history")
    suspend fun clearHistory()

    @Query("DELETE FROM watch_history WHERE videoId = :videoId")
    suspend fun deleteHistoryItem(videoId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun createPlaylist(item: PlaylistEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addToPlaylist(item: PlaylistVideoEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addToPlaylistIfAbsent(item: PlaylistVideoEntity): Long

    @Query("SELECT * FROM playlists ORDER BY createdAt DESC")
    fun observePlaylists(): Flow<List<PlaylistEntity>>

    @Query("SELECT * FROM playlist_videos WHERE playlistId = :playlistId ORDER BY sortOrder ASC")
    fun observePlaylistVideos(playlistId: String): Flow<List<PlaylistVideoEntity>>

    @Query("SELECT COUNT(*) FROM playlist_videos WHERE playlistId = :playlistId")
    suspend fun playlistVideoCount(playlistId: String): Int

    @Query("DELETE FROM playlist_videos WHERE playlistId = :playlistId AND videoId = :videoId")
    suspend fun removePlaylistVideo(playlistId: String, videoId: String)

    @Query("DELETE FROM playlist_videos WHERE playlistId = :playlistId")
    suspend fun clearPlaylistVideos(playlistId: String)

    @Query("DELETE FROM playlists WHERE playlistId = :playlistId")
    suspend fun removePlaylist(playlistId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveVideo(item: SavedVideoEntity)

    @Query("DELETE FROM saved_videos WHERE videoId = :videoId")
    suspend fun removeSavedVideo(videoId: String)

    @Query("SELECT * FROM saved_videos ORDER BY savedAt DESC")
    fun observeSavedVideos(): Flow<List<SavedVideoEntity>>

    @Query("SELECT * FROM playback_queue ORDER BY queueOrder ASC")
    suspend fun getPlaybackQueue(): List<QueueItemEntity>

    @Query("DELETE FROM playback_queue")
    suspend fun clearPlaybackQueue()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun savePlaybackQueue(items: List<QueueItemEntity>)

    @Query("SELECT * FROM audio_library ORDER BY savedAt DESC")
    fun observeAudioLibrary(): Flow<List<AudioLibraryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveAudioTrack(item: AudioLibraryEntity)

    @Query("DELETE FROM audio_library WHERE videoId = :videoId")
    suspend fun removeAudioTrack(videoId: String)

    @Query("SELECT * FROM audio_queue ORDER BY queueOrder ASC")
    suspend fun getAudioQueue(): List<AudioQueueEntity>

    @Query("SELECT * FROM audio_queue ORDER BY queueOrder ASC")
    fun observeAudioQueue(): Flow<List<AudioQueueEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveAudioQueue(items: List<AudioQueueEntity>)

    @Transaction
    suspend fun replaceAudioQueue(items: List<AudioQueueEntity>) {
        clearAudioQueue()
        if (items.isNotEmpty()) saveAudioQueue(items)
    }

    @Query("DELETE FROM audio_queue")
    suspend fun clearAudioQueue()

    @Query("SELECT * FROM audio_history ORDER BY playedAt DESC LIMIT :limit")
    fun observeAudioHistory(limit: Int = 100): Flow<List<AudioHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun recordAudioHistory(item: AudioHistoryEntity)

    @Query("DELETE FROM audio_history")
    suspend fun clearAudioHistory()


    @Query("SELECT * FROM lyrics_cache WHERE videoId = :videoId LIMIT 1")
    suspend fun getLyricsCache(videoId: String): LyricsCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveLyricsCache(item: LyricsCacheEntity)

    @Query("UPDATE lyrics_cache SET userOffsetMs = :offsetMs WHERE videoId = :videoId")
    suspend fun updateLyricsOffset(videoId: String, offsetMs: Long)

    @Query("DELETE FROM lyrics_line_fts WHERE videoId = :videoId")
    suspend fun clearLyricsSearchLines(videoId: String)

    @Insert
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

    /**
     * Allocate the next order and insert under one Room transaction. Without
     * this boundary, concurrent adds can both observe the same MAX(sortOrder)
     * and collide with the playlist/order unique index.
     */
    @Transaction
    suspend fun addAudioPlaylistTrackToEnd(track: AudioPlaylistTrackEntity): Long {
        val nextOrder = nextAudioPlaylistSortOrder(track.playlistId)
        return addAudioPlaylistTrack(track.copy(sortOrder = nextOrder))
    }

    @Query("DELETE FROM audio_playlist_tracks WHERE playlistId = :playlistId AND videoId = :videoId")
    suspend fun removeAudioPlaylistTrack(playlistId: String, videoId: String)

    @Query("DELETE FROM audio_playlist_tracks WHERE playlistId = :playlistId")
    suspend fun clearAudioPlaylistTracks(playlistId: String)

    // Read-only snapshots used by the staged, non-destructive organ imports.
    @Query("SELECT * FROM subscriptions ORDER BY channelName COLLATE NOCASE")
    suspend fun snapshotSubscriptions(): List<SubscriptionEntity>

    @Query("SELECT * FROM feed_items ORDER BY publishedAt DESC")
    suspend fun snapshotFeedItems(): List<FeedItemEntity>

    @Query("SELECT * FROM watch_history ORDER BY watchedAt DESC")
    suspend fun snapshotWatchHistory(): List<WatchHistoryEntity>

    @Query("SELECT * FROM playlists ORDER BY createdAt ASC")
    suspend fun snapshotPlaylists(): List<PlaylistEntity>

    @Query("SELECT * FROM playlist_videos ORDER BY playlistId ASC, sortOrder ASC")
    suspend fun snapshotPlaylistVideos(): List<PlaylistVideoEntity>

    @Query("SELECT * FROM saved_videos ORDER BY savedAt DESC")
    suspend fun snapshotSavedVideos(): List<SavedVideoEntity>

    @Query("SELECT * FROM playback_queue ORDER BY queueOrder ASC")
    suspend fun snapshotPlaybackQueue(): List<QueueItemEntity>

    @Query("SELECT * FROM bhavishya_preferences ORDER BY updatedAt DESC")
    suspend fun snapshotBhavishyaPreferences(): List<BhavishyaPreferenceEntity>

    // Read-only snapshots used by the staged, non-destructive Swarlyx import.
    @Query("SELECT * FROM audio_library ORDER BY savedAt DESC")
    suspend fun snapshotAudioLibrary(): List<AudioLibraryEntity>

    @Query("SELECT * FROM audio_queue ORDER BY queueOrder ASC")
    suspend fun snapshotAudioQueue(): List<AudioQueueEntity>

    @Query("SELECT * FROM audio_history ORDER BY playedAt DESC")
    suspend fun snapshotAudioHistory(): List<AudioHistoryEntity>

    @Query("SELECT * FROM lyrics_cache")
    suspend fun snapshotLyricsCache(): List<LyricsCacheEntity>

    @Query("SELECT * FROM audio_playlists ORDER BY createdAt ASC")
    suspend fun snapshotAudioPlaylists(): List<AudioPlaylistEntity>

    @Query("SELECT * FROM audio_playlist_tracks ORDER BY playlistId ASC, sortOrder ASC")
    suspend fun snapshotAudioPlaylistTracks(): List<AudioPlaylistTrackEntity>
}
