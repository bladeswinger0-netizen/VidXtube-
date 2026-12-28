package app.vidxtube.core.database

import androidx.room.Room
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LegacyOrganVaultImporterTest {
    @Test
    fun importsAndQuarantinesPlaintextSwarlyxOnlyAfterVerification() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        context.deleteDatabase("vidxly-vault.db")
        context.deleteDatabase("swarlyx-vault.db")
        val old = Room.databaseBuilder(context, SwarlyxVault::class.java, "swarlyx-vault.db")
            .addMigrations(SwarlyxVaultMigrations.MIGRATION_1_2).allowMainThreadQueries().build()
        old.dao().importLibrary(listOf(
            AudioLibraryEntity("track-1", "Track", "Artist", null, null, 120_000L,
                "https://music.youtube.com/watch?v=track-1", 10L)
        ))
        old.dao().importLyrics(listOf(
            LyricsCacheEntity("track-1", "Track", "Artist", "first line\\nsecond line",
                "local", true, 0L, 11L)
        ))
        old.dao().importLyricsIndex(listOf(LyricsLineFtsEntity("track-1", "first line")))
        old.close()
        val vidxlyDatabase = Room.inMemoryDatabaseBuilder(context, VidxlyVault::class.java)
            .addMigrations(VidxlyVaultMigrations.MIGRATION_1_2).allowMainThreadQueries().build()
        val swarlyxDatabase = Room.inMemoryDatabaseBuilder(context, SwarlyxVault::class.java)
            .addMigrations(SwarlyxVaultMigrations.MIGRATION_1_2).allowMainThreadQueries().build()
        val handles = OrganVaultHandles(
            vidxly = vidxlyDatabase.dao(),
            swarlyx = swarlyxDatabase.dao(),
            vidxlyDatabase = vidxlyDatabase,
            swarlyxDatabase = swarlyxDatabase
        )
        try {
            LegacyOrganVaultImporter.migrateExisting(context, handles)
            assertEquals("Track", handles.swarlyx.snapshotLibrary().single().title)
            assertEquals("first line", handles.swarlyx.snapshotLyricsIndex().single().lineText)
            assertFalse(context.getDatabasePath("swarlyx-vault.db").exists())
        } finally {
            handles.vidxlyDatabase.close()
            handles.swarlyxDatabase.close()
        }
    }

    @Test
    fun importsAndQuarantinesPlaintextVidxlyOnlyAfterVerification() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        context.deleteDatabase("vidxly-vault.db")
        context.deleteDatabase("swarlyx-vault.db")
        val old = Room.databaseBuilder(context, VidxlyVault::class.java, "vidxly-vault.db")
            .addMigrations(VidxlyVaultMigrations.MIGRATION_1_2).allowMainThreadQueries().build()
        old.dao().importSubscriptions(listOf(
            SubscriptionEntity("c1", "Channel", "https://example.test/rss", null, 1L)
        ))
        old.close()
        val destination = Room.inMemoryDatabaseBuilder(context, VidxlyVault::class.java)
            .addMigrations(VidxlyVaultMigrations.MIGRATION_1_2).allowMainThreadQueries().build()
        val swarlyxDatabase = Room.inMemoryDatabaseBuilder(context, SwarlyxVault::class.java)
            .addMigrations(SwarlyxVaultMigrations.MIGRATION_1_2).allowMainThreadQueries().build()
        val handles = OrganVaultHandles(
            vidxly = destination.dao(),
            swarlyx = swarlyxDatabase.dao(),
            vidxlyDatabase = destination,
            swarlyxDatabase = swarlyxDatabase
        )
        try {
            LegacyOrganVaultImporter.migrateExisting(context, handles)
            assertEquals("Channel", destination.dao().snapshotSubscriptions().single().channelName)
            assertFalse(context.getDatabasePath("vidxly-vault.db").exists())
            assertTrue(File(context.noBackupFilesDir, "database-recovery").listFiles()?.isNotEmpty() == true)
        } finally {
            handles.vidxlyDatabase.close()
            handles.swarlyxDatabase.close()
        }
    }
}
