package app.vidxtube.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [SubscriptionEntity::class, FeedItemEntity::class, WatchHistoryEntity::class,
        PlaylistEntity::class, PlaylistVideoEntity::class, SavedVideoEntity::class, QueueItemEntity::class,
        AudioLibraryEntity::class, AudioQueueEntity::class, AudioHistoryEntity::class,
        AudioPlaylistEntity::class, AudioPlaylistTrackEntity::class, LyricsCacheEntity::class,
        LyricsLineFtsEntity::class, BhavishyaPreferenceEntity::class],
    version = 8,
    exportSchema = true
)
abstract class VidXtubeDatabase : RoomDatabase() {
    abstract fun dao(): VidXtubeDao

    companion object {
        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS bhavishya_preferences (domain TEXT NOT NULL, contentId TEXT NOT NULL, creatorId TEXT, feedback INTEGER NOT NULL, updatedAt INTEGER NOT NULL, PRIMARY KEY(domain, contentId))")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_bhavishya_preferences_domain_creatorId ON bhavishya_preferences(domain, creatorId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_bhavishya_preferences_updatedAt ON bhavishya_preferences(updatedAt)")
            }
        }
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS playback_queue (videoId TEXT NOT NULL, title TEXT NOT NULL, channelId TEXT, channelName TEXT, thumbnailUrl TEXT, durationSeconds INTEGER, videoUrl TEXT NOT NULL, queueOrder INTEGER NOT NULL, PRIMARY KEY(videoId))")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_playback_queue_queueOrder ON playback_queue(queueOrder)")
            }
        }
        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE VIRTUAL TABLE IF NOT EXISTS lyrics_line_fts USING FTS4(videoId TEXT NOT NULL, lineText TEXT NOT NULL)")
                db.execSQL("WITH RECURSIVE lyric_lines(videoId, remaining, lineText) AS (SELECT videoId, replace(rawLyrics, char(13), '') || char(10), '' FROM lyrics_cache UNION ALL SELECT videoId, substr(remaining, instr(remaining, char(10)) + 1), substr(remaining, 1, instr(remaining, char(10)) - 1) FROM lyric_lines WHERE remaining <> '') INSERT INTO lyrics_line_fts(videoId, lineText) SELECT videoId, trim(lineText) FROM lyric_lines WHERE trim(lineText) <> ''")
            }
        }
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS lyrics_cache (videoId TEXT NOT NULL, trackName TEXT NOT NULL, artistName TEXT NOT NULL, rawLyrics TEXT NOT NULL, provider TEXT NOT NULL, isSynced INTEGER NOT NULL, userOffsetMs INTEGER NOT NULL DEFAULT 0, updatedAt INTEGER NOT NULL, PRIMARY KEY(videoId))")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_lyrics_cache_updatedAt ON lyrics_cache(updatedAt)")
            }
        }
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS audio_playlists (playlistId TEXT NOT NULL, name TEXT NOT NULL, createdAt INTEGER NOT NULL, PRIMARY KEY(playlistId))")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_audio_playlists_createdAt ON audio_playlists(createdAt)")
                db.execSQL("CREATE TABLE IF NOT EXISTS audio_playlist_tracks (playlistId TEXT NOT NULL, videoId TEXT NOT NULL, title TEXT NOT NULL, artistName TEXT, artistId TEXT, artworkUrl TEXT, durationMs INTEGER, watchUrl TEXT NOT NULL, sortOrder INTEGER NOT NULL, PRIMARY KEY(playlistId, videoId), FOREIGN KEY(playlistId) REFERENCES audio_playlists(playlistId) ON UPDATE NO ACTION ON DELETE CASCADE)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_audio_playlist_tracks_playlistId_sortOrder ON audio_playlist_tracks(playlistId, sortOrder)")
            }
        }
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS audio_library (videoId TEXT NOT NULL, title TEXT NOT NULL, artistName TEXT, artistId TEXT, artworkUrl TEXT, durationMs INTEGER, watchUrl TEXT NOT NULL, savedAt INTEGER NOT NULL, PRIMARY KEY(videoId))")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_audio_library_savedAt ON audio_library(savedAt)")
                db.execSQL("CREATE TABLE IF NOT EXISTS audio_queue (videoId TEXT NOT NULL, title TEXT NOT NULL, artistName TEXT, artistId TEXT, artworkUrl TEXT, durationMs INTEGER, watchUrl TEXT NOT NULL, queueOrder INTEGER NOT NULL, PRIMARY KEY(videoId))")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_audio_queue_queueOrder ON audio_queue(queueOrder)")
                db.execSQL("CREATE TABLE IF NOT EXISTS audio_history (videoId TEXT NOT NULL, title TEXT NOT NULL, artistName TEXT, artworkUrl TEXT, durationMs INTEGER, watchUrl TEXT NOT NULL, playedAt INTEGER NOT NULL, PRIMARY KEY(videoId))")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_audio_history_playedAt ON audio_history(playedAt)")
            }
        }
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE playlist_videos ADD COLUMN title TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE playlist_videos ADD COLUMN videoUrl TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE playlist_videos ADD COLUMN thumbnailUrl TEXT")
                db.execSQL("ALTER TABLE playlist_videos ADD COLUMN channelName TEXT")
                db.execSQL("ALTER TABLE playlist_videos ADD COLUMN durationSeconds INTEGER")
            }
        }
    }
}
