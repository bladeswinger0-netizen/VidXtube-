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
