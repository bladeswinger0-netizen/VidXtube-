package app.vidxtube.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [SubscriptionEntity::class, FeedItemEntity::class, WatchHistoryEntity::class,
        PlaylistEntity::class, PlaylistVideoEntity::class, SavedVideoEntity::class, QueueItemEntity::class,
        AudioLibraryEntity::class, AudioQueueEntity::class, AudioHistoryEntity::class],
    version = 4,
    exportSchema = true
)
abstract class VidXtubeDatabase : RoomDatabase() {
    abstract fun dao(): VidXtubeDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS playback_queue (videoId TEXT NOT NULL, title TEXT NOT NULL, channelId TEXT, channelName TEXT, thumbnailUrl TEXT, durationSeconds INTEGER, videoUrl TEXT NOT NULL, queueOrder INTEGER NOT NULL, PRIMARY KEY(videoId))")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_playback_queue_queueOrder ON playback_queue(queueOrder)")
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
