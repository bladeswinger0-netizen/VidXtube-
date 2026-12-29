package app.vidxtube.core.database

import android.content.Context
import android.content.ContextWrapper
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlinx.coroutines.runBlocking
import java.io.File
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class SqlCipherVaultInstrumentedTest {
    @Test
    fun bothOrgansPersistIndependentlyAndCorruptCiphertextIsQuarantined() = runBlocking {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
        val root = File(app.cacheDir, "batch1-sqlcipher-${UUID.randomUUID()}")
        val isolated = object : ContextWrapper(app) {
            override fun getApplicationContext(): Context = this
            override fun getDatabasePath(name: String): File =
                File(File(root, "databases").also { it.mkdirs() }, name)
            override fun getNoBackupFilesDir(): File =
                File(root, "no_backup").also { it.mkdirs() }
        }
        try {
            val handles = OrganVaultFactory.open(isolated)
            val channelId = "batch1-test-${UUID.randomUUID()}"
            try {
                handles.vidxly.saveSubscription(
                    SubscriptionEntity(channelId, "Encryption test", "https://example.test/rss", null, 1L)
                )
                assertTrue(handles.vidxly.snapshotSubscriptions().any { it.channelId == channelId })
                assertNull(handles.swarlyx.getAudioTrack(channelId))
                assertTrue(isSqlCipher(isolated.getDatabasePath(VaultId.VIDXLY.databaseName)))
                assertTrue(isSqlCipher(isolated.getDatabasePath(VaultId.SWARLYX.databaseName)))

                val videoKey = VaultKeyManager.getOrCreatePassphrase(isolated, VaultId.VIDXLY)
                val audioKey = VaultKeyManager.getOrCreatePassphrase(isolated, VaultId.SWARLYX)
                try {
                    assertFalse(videoKey.contentEquals(audioKey))
                } finally {
                    videoKey.fill(0)
                    audioKey.fill(0)
                }
            } finally {
                handles.close()
            }

            val reopened = OrganVaultFactory.open(isolated)
            try {
                assertTrue(reopened.vidxly.snapshotSubscriptions().any { it.channelId == channelId })
                assertNull(reopened.swarlyx.getAudioTrack(channelId))
            } finally {
                reopened.close()
            }

            val lostKeyRoot = File(app.cacheDir, "batch1-lost-key-${UUID.randomUUID()}")
            val lostKeyContext = isolatedContext(app, lostKeyRoot)
            val lostKeyHandles = OrganVaultFactory.open(lostKeyContext)
            lostKeyHandles.vidxly.saveSubscription(
                SubscriptionEntity("lost-key-test", "Must remain locked", "https://example.test/rss", null, 1L)
            )
            lostKeyHandles.close()
            File(lostKeyContext.noBackupFilesDir, "vault-keys/vidxly.key").delete()
            val lostKeyFailure = runCatching { OrganVaultFactory.open(lostKeyContext) }.exceptionOrNull()
            assertTrue(lostKeyFailure is VaultKeyUnavailableException)
            assertTrue(lostKeyContext.getDatabasePath(VaultId.VIDXLY.databaseName).exists())
            lostKeyRoot.deleteRecursively()

            val damaged = isolated.getDatabasePath(VaultId.VIDXLY.databaseName)
            val bytes = damaged.readBytes()
            bytes[0] = (bytes[0].toInt() xor 0x55).toByte()
            damaged.writeBytes(bytes)
            val recovered = OrganVaultFactory.open(isolated)
            try {
                assertTrue(isSqlCipher(damaged))
                val recoveryRoot = File(isolated.noBackupFilesDir, "database-recovery")
                assertTrue(recoveryRoot.listFiles()?.isNotEmpty() == true)
                assertTrue(recovered.vidxly.snapshotSubscriptions().isEmpty())
                assertTrue(recovered.swarlyx.snapshotLibrary().isEmpty())
            } finally {
                recovered.close()
            }
        } finally {
            root.deleteRecursively()
        }
    }

    private fun isolatedContext(app: Context, root: File): Context = object : ContextWrapper(app) {
        override fun getApplicationContext(): Context = this
        override fun getDatabasePath(name: String): File =
            File(File(root, "databases").also { it.mkdirs() }, name)
        override fun getNoBackupFilesDir(): File =
            File(root, "no_backup").also { it.mkdirs() }
    }

    private fun isSqlCipher(file: File): Boolean {
        val header = ByteArray(16)
        file.inputStream().use { it.read(header) }
        return !header.copyOfRange(0, 15).contentEquals("SQLite format 3".toByteArray())
    }
}
