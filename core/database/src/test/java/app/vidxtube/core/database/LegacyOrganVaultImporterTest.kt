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
        val handles = OrganVaultHandles(
            destination,
            Room.inMemoryDatabaseBuilder(context, SwarlyxVault::class.java)
                .addMigrations(SwarlyxVaultMigrations.MIGRATION_1_2).allowMainThreadQueries().build()
        )
        try {
            LegacyOrganVaultImporter.migrateExisting(context, handles)
            assertEquals("Channel", destination.dao().snapshotSubscriptions().single().channelName)
            assertFalse(context.getDatabasePath("vidxly-vault.db").exists())
            assertTrue(File(context.noBackupFilesDir, "database-recovery").listFiles()?.isNotEmpty() == true)
        } finally {
            handles.vidxly.close()
            handles.swarlyx.close()
        }
    }
}
