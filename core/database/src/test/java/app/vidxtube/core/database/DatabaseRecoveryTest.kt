package app.vidxtube.core.database

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DatabaseRecoveryTest {
    @Test
    fun quarantinePreservesDatabaseAndWalWithoutDeletingTheirContents() {
        val context = RuntimeEnvironment.getApplication()
        val database = context.getDatabasePath("recovery-test.db")
        database.parentFile?.mkdirs()
        database.writeText("main database bytes")
        val wal = java.io.File(database.path + "-wal")
        wal.writeText("wal bytes")

        val receipt = DatabaseRecovery.quarantine(
            context,
            "recovery-test.db",
            "test corruption"
        )

        assertFalse(database.exists())
        assertFalse(wal.exists())
        assertEquals("main database bytes", java.io.File(receipt.recoveryDirectory, database.name).readText())
        assertEquals("wal bytes", java.io.File(receipt.recoveryDirectory, wal.name).readText())
        assertTrue(receipt.manifest.isFile)
        assertEquals(2, receipt.preservedFiles.size)
        assertTrue(DatabaseRecovery.hasUnresolvedRecovery(context, "recovery-test.db"))
    }


    @Test
    fun verifiedMigrationQuarantineDoesNotBlockFutureStartup() {
        val context = RuntimeEnvironment.getApplication()
        val database = context.getDatabasePath("verified-migration.db")
        database.parentFile?.mkdirs()
        database.writeText("legacy database bytes")

        DatabaseRecovery.quarantine(
            context,
            "verified-migration.db",
            "import verified",
            requiresManualRecovery = false
        )

        assertFalse(DatabaseRecovery.hasUnresolvedRecovery(context, "verified-migration.db"))
        DatabaseRecovery.requireNoUnresolvedRecovery(context, "verified-migration.db")
    }

    @Test
    fun unresolvedQuarantineBlocksAutomaticDatabaseRecreation() {
        val context = RuntimeEnvironment.getApplication()
        val database = context.getDatabasePath("blocked-recovery.db")
        database.parentFile?.mkdirs()
        database.writeText("original bytes")
        DatabaseRecovery.quarantine(context, "blocked-recovery.db", "corrupt legacy source")

        assertFalse(database.exists())
        assertTrue(DatabaseRecovery.hasUnresolvedRecovery(context, "blocked-recovery.db"))
        try {
            DatabaseRecovery.requireNoUnresolvedRecovery(context, "blocked-recovery.db")
            throw AssertionError("Expected unresolved recovery to block startup")
        } catch (expected: IllegalStateException) {
            assertTrue(expected.message.orEmpty().contains("Automatic recreation is blocked"))
        }
    }

    @Test
    fun incompleteQuarantineWithoutManifestStillBlocksStartup() {
        val context = RuntimeEnvironment.getApplication()
        val root = java.io.File(context.noBackupFilesDir, "database-recovery")
        val incomplete = java.io.File(root, "interrupted-recovery-123-uuid")
        assertTrue(incomplete.mkdirs())

        assertTrue(DatabaseRecovery.hasUnresolvedRecovery(context, "interrupted-recovery.db"))
    }
    @Test(expected = IllegalArgumentException::class)
    fun rejectsPathTraversalDatabaseNames() {
        DatabaseRecovery.quarantine(
            RuntimeEnvironment.getApplication(),
            "../outside.db",
            "invalid name"
        )
    }
}
