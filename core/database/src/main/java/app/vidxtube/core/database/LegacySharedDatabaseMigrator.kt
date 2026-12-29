package app.vidxtube.core.database

import android.content.Context
import androidx.room.Room
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Owns the final access to the old mixed-organ database. The app module never
 * receives its DAO: it can only request a one-way migration into the two
 * isolated encrypted stores. The source is quarantined after both imports
 * commit and verify successfully.
 */
object LegacySharedDatabaseMigrator {
    private const val DATABASE_NAME = "vidxtube-local.db"

    suspend fun migrate(context: Context, destinations: OrganVaultHandles): Boolean =
        withContext(Dispatchers.IO) {
            val app = context.applicationContext
            DatabaseRecovery.requireNoUnresolvedRecovery(app, DATABASE_NAME)
            val file = app.getDatabasePath(DATABASE_NAME)
            if (!file.exists()) {
                val orphanedSidecars = listOf("-wal", "-shm", "-journal")
                    .map { suffix -> File(file.path + suffix) }
                    .any(File::exists)
                if (orphanedSidecars) {
                    val receipt = DatabaseRecovery.quarantine(
                        app, DATABASE_NAME, "SQLite sidecars found without the shared database file"
                    )
                    android.util.Log.e(
                        "VidXtubeDatabase",
                        "Orphaned legacy sidecars preserved at ${receipt.recoveryDirectory.absolutePath}"
                    )
                    DatabaseRecovery.requireNoUnresolvedRecovery(app, DATABASE_NAME)
                }
                return@withContext false
            }

            var opened: VidXtubeDatabase? = null
            try {
                val legacy = Room.databaseBuilder(app, VidXtubeDatabase::class.java, DATABASE_NAME)
                    .addMigrations(
                        VidXtubeDatabase.MIGRATION_1_2,
                        VidXtubeDatabase.MIGRATION_2_3,
                        VidXtubeDatabase.MIGRATION_3_4,
                        VidXtubeDatabase.MIGRATION_4_5,
                        VidXtubeDatabase.MIGRATION_5_6,
                        VidXtubeDatabase.MIGRATION_6_7,
                        VidXtubeDatabase.MIGRATION_7_8
                    )
                    .build()
                opened = legacy
                SwarlyxLegacyImporter.migrateIfNeeded(legacy, destinations.swarlyxDatabase)
                VidxlyLegacyImporter.migrateIfNeeded(legacy, destinations.vidxlyDatabase)
            } catch (failure: Throwable) {
                runCatching { opened?.close() }
                if (DatabaseRecovery.isCorruptionFailure(failure)) {
                    val receipt = DatabaseRecovery.quarantine(
                        app, DATABASE_NAME, "Legacy shared database corruption; preserved for recovery"
                    )
                    android.util.Log.e(
                        "VidXtubeDatabase",
                        "Corrupt legacy database preserved at ${receipt.recoveryDirectory.absolutePath}",
                        failure
                    )
                }
                throw failure
            }
            opened?.close()

            DatabaseRecovery.quarantine(
                app,
                DATABASE_NAME,
                "Both organ imports committed and verified in their isolated encrypted vaults",
                requiresManualRecovery = false
            )
            true
        }
}
