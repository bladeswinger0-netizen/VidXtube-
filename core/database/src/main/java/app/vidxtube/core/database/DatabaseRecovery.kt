package app.vidxtube.core.database

import android.content.Context
import android.database.sqlite.SQLiteDatabaseCorruptException
import android.database.sqlite.SQLiteException
import java.io.File
import java.io.FileOutputStream
import java.util.Properties
import java.util.UUID

data class DatabaseRecoveryReceipt(
    val recoveryDirectory: File,
    val preservedFiles: List<File>,
    val manifest: File
)

/**
 * Non-destructive quarantine for a database that the caller has already
 * closed and classified as corrupt/unopenable. It never opens, repairs,
 * truncates, or deletes a database. All present SQLite sidecars are moved
 * with the main file so a recoverable WAL is not discarded.
 */
object DatabaseRecovery {
    private val suffixes = listOf("", "-wal", "-shm", "-journal")

    fun isCorruptionFailure(failure: Throwable): Boolean =
        generateSequence(failure) { it.cause }.any { cause ->
            val message = cause.message.orEmpty().lowercase()
            val sqliteType = cause.javaClass.simpleName.contains("SQLite", ignoreCase = true)
            cause is SQLiteDatabaseCorruptException ||
                (sqliteType && (cause is SQLiteException ||
                    message.contains("malformed") || message.contains("not a database") ||
                    message.contains("disk image")))
        }

    @Synchronized
    fun quarantine(
        context: Context,
        databaseName: String,
        reason: String,
        requiresManualRecovery: Boolean = true
    ): DatabaseRecoveryReceipt {
        require(databaseName.isNotBlank() && File(databaseName).name == databaseName &&
            !databaseName.contains("..")) { "Database name must be a plain filename" }

        val app = context.applicationContext
        val database = app.getDatabasePath(databaseName)
        val present = suffixes.map { suffix -> File(database.path + suffix) }
            .filter(File::exists)
        require(present.isNotEmpty()) { "No database or SQLite sidecar exists to preserve" }

        val root = File(app.noBackupFilesDir, "database-recovery")
        if (!root.exists() && !root.mkdirs()) {
            throw IllegalStateException("Cannot create protected recovery directory")
        }
        val recovery = File(root, "${databaseName.substringBeforeLast('.', databaseName)}-${System.currentTimeMillis()}-${UUID.randomUUID()}")
        if (!recovery.mkdirs()) throw IllegalStateException("Cannot create recovery quarantine")

        val moved = mutableListOf<Pair<File, File>>()
        try {
            present.forEach { source ->
                val destination = File(recovery, source.name)
                if (destination.exists() || !source.renameTo(destination)) {
                    throw IllegalStateException("Unable to preserve database file: ${source.name}")
                }
                moved += source to destination
            }

            val manifest = File(recovery, "RECOVERY.properties")
            val properties = Properties().apply {
                setProperty("format", "1")
                setProperty("database", databaseName)
                setProperty("reason", reason.replace(Regex("[\\r\\n\\u0000-\\u001f]"), " ").take(256))
                setProperty("state", if (requiresManualRecovery) "recovery_required" else "migration_verified")
                setProperty("createdAtEpochMs", System.currentTimeMillis().toString())
                setProperty("preservedFiles", moved.joinToString(",") { it.second.name })
            }
            FileOutputStream(manifest).use { output ->
                properties.store(output, "VidXtube non-destructive database recovery")
                output.fd.sync()
            }
            return DatabaseRecoveryReceipt(recovery, moved.map { it.second }, manifest)
        } catch (failure: Throwable) {
            // Roll back any partial move. Never delete either the source or
            // the quarantined copy if rollback itself cannot be completed.
            moved.asReversed().forEach { (source, destination) ->
                if (destination.exists() && !source.exists()) destination.renameTo(source)
            }
            throw failure
        }
    }

    /**
     * A quarantined database is not equivalent to an empty database. Until
     * recovery is explicitly resolved, startup must not create a replacement
     * store and allow new writes to obscure the preserved original.
     *
     * Manifests written by older versions without a state are treated as
     * unresolved for safety.
     */
    fun hasUnresolvedRecovery(context: Context, databaseName: String): Boolean {
        require(databaseName.isNotBlank() && File(databaseName).name == databaseName &&
            !databaseName.contains("..")) { "Database name must be a plain filename" }
        val root = File(context.applicationContext.noBackupFilesDir, "database-recovery")
        val recoveryPrefix = databaseName.substringBeforeLast('.', databaseName) + "-"
        val directories = root.listFiles()?.filter {
            it.isDirectory && it.name.startsWith(recoveryPrefix)
        } ?: return false
        return directories.any { directory ->
            val manifest = File(directory, "RECOVERY.properties")
            // A crash or failed rollback can leave a quarantine directory
            // before its manifest is durably written. Treat it as unresolved.
            if (!manifest.isFile) return@any true
            runCatching {
                val properties = Properties()
                manifest.inputStream().use(properties::load)
                properties.getProperty("database") == databaseName &&
                    properties.getProperty("state") != "migration_verified"
            }.getOrDefault(true)
        }
    }

    fun requireNoUnresolvedRecovery(context: Context, databaseName: String) {
        check(!hasUnresolvedRecovery(context, databaseName)) {
            "The $databaseName database was preserved in recovery quarantine. " +
                "Automatic recreation is blocked to prevent silent data loss; restore or explicitly resolve the preserved database first."
        }
    }
}
