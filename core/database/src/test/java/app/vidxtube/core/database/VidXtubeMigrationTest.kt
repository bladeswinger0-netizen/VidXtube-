package app.vidxtube.core.database

import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class VidXtubeMigrationTest {
    @Test
    fun versionSixToSevenIndexesEachNonBlankLyricLine() {
        val context = RuntimeEnvironment.getApplication()
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(null)
                .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                    override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                        db.execSQL("""
                            CREATE TABLE lyrics_cache (
                                videoId TEXT NOT NULL PRIMARY KEY,
                                trackName TEXT NOT NULL,
                                artistName TEXT NOT NULL,
                                rawLyrics TEXT NOT NULL,
                                provider TEXT NOT NULL,
                                isSynced INTEGER NOT NULL,
                                userOffsetMs INTEGER NOT NULL DEFAULT 0,
                                updatedAt INTEGER NOT NULL
                            )
                        """.trimIndent())
                        db.execSQL(
                            "INSERT INTO lyrics_cache VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                            arrayOf<Any?>("track-1", "Track", "Artist", "first line\n\nsecond line\r\nthird line", "test", 1, 0, 1)
                        )
                    }
                    override fun onUpgrade(db: androidx.sqlite.db.SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        try {
            val db = helper.writableDatabase
            VidXtubeDatabase.MIGRATION_6_7.migrate(db)
            val cursor = db.query("SELECT lineText FROM lyrics_line_fts WHERE videoId = 'track-1' ORDER BY rowid")
            val lines = mutableListOf<String>()
            cursor.use { while (it.moveToNext()) lines += it.getString(0) }
            assertEquals(listOf("first line", "second line", "third line"), lines)
        } finally {
            helper.close()
        }
    }
}
