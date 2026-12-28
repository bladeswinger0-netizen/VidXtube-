package app.vidxtube.core.database

import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class VidXtubeMigrationChainTest {
    @Test
    fun upgradesLegacySchemaFromVersionOneThroughEightWithoutDroppingData() {
        val context = RuntimeEnvironment.getApplication()
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(null)
                .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                    override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                        db.execSQL("""
                            CREATE TABLE playlist_videos (
                                playlistId TEXT NOT NULL,
                                videoId TEXT NOT NULL,
                                sortOrder INTEGER NOT NULL,
                                PRIMARY KEY(playlistId, videoId)
                            )
                        """.trimIndent())
                        db.execSQL("CREATE INDEX index_playlist_videos_videoId ON playlist_videos(videoId)")
                        db.execSQL("INSERT INTO playlist_videos VALUES ('p1', 'v1', 0)")
                    }
                    override fun onUpgrade(db: androidx.sqlite.db.SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        try {
            val db = helper.writableDatabase
            VidXtubeDatabase.MIGRATION_1_2.migrate(db)
            VidXtubeDatabase.MIGRATION_2_3.migrate(db)
            VidXtubeDatabase.MIGRATION_3_4.migrate(db)
            VidXtubeDatabase.MIGRATION_4_5.migrate(db)
            VidXtubeDatabase.MIGRATION_5_6.migrate(db)
            VidXtubeDatabase.MIGRATION_6_7.migrate(db)
            VidXtubeDatabase.MIGRATION_7_8.migrate(db)

            db.query("SELECT title, videoUrl FROM playlist_videos WHERE playlistId='p1' AND videoId='v1'").use {
                assertTrue(it.moveToFirst())
                assertEquals("", it.getString(0))
                assertEquals("", it.getString(1))
            }
            val expectedTables = setOf(
                "playback_queue", "audio_library", "audio_queue", "audio_history",
                "audio_playlists", "audio_playlist_tracks", "lyrics_cache",
                "lyrics_line_fts", "bhavishya_preferences"
            )
            val cursor = db.query("SELECT name FROM sqlite_master WHERE type='table'")
            val actualTables = mutableSetOf<String>()
            cursor.use { while (it.moveToNext()) actualTables += it.getString(0) }
            assertTrue(actualTables.containsAll(expectedTables))
        } finally {
            helper.close()
        }
    }
}
