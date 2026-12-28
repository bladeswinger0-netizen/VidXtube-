package app.vidxtube.core.database

import android.content.Context
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

/**
 * SQLCipher 4 Room-2 integration. The native library must be loaded before
 * Room asks the helper to open a database. One independent Keystore-wrapped
 * random key is supplied for each vault.
 *
 * The returned factory retains its key for the lifetime of the Room helper;
 * callers must not zero the byte array while Room is using the factory.
 */
object SqlCipherRoomSupport {
    @Volatile private var loaded = false

    @Synchronized
    fun loadNativeLibrary() {
        if (!loaded) {
            System.loadLibrary("sqlcipher")
            loaded = true
        }
    }

    fun openHelperFactory(context: Context, vault: VaultId): SupportOpenHelperFactory {
        loadNativeLibrary()
        val key = VaultKeyManager.getOrCreatePassphrase(context, vault)
        return SupportOpenHelperFactory(key, null, true)
    }
}
