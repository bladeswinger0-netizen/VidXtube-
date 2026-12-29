package app.vidxtube.core.database

import android.database.sqlite.SQLiteDatabaseCorruptException
import android.database.sqlite.SQLiteException
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DatabaseCorruptionClassifierTest {
    @Test fun recognizesCorruptDatabaseFailures() {
        assertTrue(DatabaseRecovery.isCorruptionFailure(SQLiteDatabaseCorruptException("corrupt")))
        assertTrue(DatabaseRecovery.isCorruptionFailure(SQLiteException("database disk image is malformed")))
        assertTrue(DatabaseRecovery.isCorruptionFailure(IllegalStateException("wrapped",
            IllegalStateException("file is not a database"))))
    }

    @Test fun doesNotQuarantineTransientSqliteFailures() {
        assertFalse(DatabaseRecovery.isCorruptionFailure(SQLiteException("database is locked")))
        assertFalse(DatabaseRecovery.isCorruptionFailure(IllegalStateException("unrelated failure")))
    }
}
