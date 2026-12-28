package app.vidxtube.core.database

import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class OrganVaultMigrationTest {
    @Test
    fun bothOrganVersionOneMigrationsCreateIndependentMarkers() {
        val context = RuntimeEnvironment.getApplication()
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(null)
                .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                    override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) = Unit
                    override fun onUpgrade(db: androidx.sqlite.db.SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        try {
            val db = helper.writableDatabase
            VidxlyVaultMigrations.MIGRATION_1_2.migrate(db)
            SwarlyxVaultMigrations.MIGRATION_1_2.migrate(db)
            val cursor = db.query("SELECT name FROM sqlite_master WHERE type='table'")
            val names = mutableSetOf<String>()
            cursor.use { while (it.moveToNext()) names += it.getString(0) }
            assertTrue("vidxly_migration_state" in names)
            assertTrue("swarlyx_migration_state" in names)
        } finally {
            helper.close()
        }
    }
}
