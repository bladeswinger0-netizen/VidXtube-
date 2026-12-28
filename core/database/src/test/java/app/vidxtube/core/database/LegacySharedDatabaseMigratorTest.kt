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
class LegacySharedDatabaseMigratorTest {
    @Test
    fun importsBothOrgansThenQuarantinesTheMixedSource() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        context.deleteDatabase("vidxtube-local.db")
        val legacy = Room.databaseBuilder(context, VidXtubeDatabase::class.java, "vidxtube-local.db")
            .addMigrations(
                VidXtubeDatabase.MIGRATION_1_2, VidXtubeDatabase.MIGRATION_2_3,
                VidXtubeDatabase.MIGRATION_3_4, VidXtubeDatabase.MIGRATION_4_5,
                VidXtubeDatabase.MIGRATION_5_6, VidXtubeDatabase.MIGRATION_6_7,
                VidXtubeDatabase.MIGRATION_7_8
            )
            .allowMainThreadQueries()
            .build()
        legacy.dao().saveSubscription(
            SubscriptionEntity("channel-1", "Channel", "https://example.test/rss", null, 1L)
        )
        legacy.dao().saveAudioTrack(
            AudioLibraryEntity("track-1", "Track", "Artist", null, null, 90_000L,
                "https://music.youtube.com/watch?v=track-1", 2L)
        )
        legacy.close()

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
            assertTrue(LegacySharedDatabaseMigrator.migrate(context, handles))
            assertEquals("Channel", handles.vidxly.snapshotSubscriptions().single().channelName)
            assertEquals("Track", handles.swarlyx.snapshotLibrary().single().title)
            assertFalse(context.getDatabasePath("vidxtube-local.db").exists())
            assertTrue(File(context.noBackupFilesDir, "database-recovery").listFiles()?.isNotEmpty() == true)
        } finally {
            handles.vidxlyDatabase.close()
            handles.swarlyxDatabase.close()
        }
    }
}
