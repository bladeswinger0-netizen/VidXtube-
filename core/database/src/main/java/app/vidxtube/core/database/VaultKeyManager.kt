package app.vidxtube.core.database

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Device-bound envelope encryption for independent SQLCipher vault keys.
 *
 * The random database key is never persisted in plaintext. Android Keystore
 * protects the AES-GCM wrapping key; the wrapped key lives in no-backup
 * storage. If a database exists but its envelope is missing or invalid, this
 * class fails closed instead of silently generating a replacement key.
 */
enum class VaultId(val databaseName: String, val keyAlias: String) {
    VIDXLY("vidxly-vault.db", "app.vidxtube.vault.vidxly.wrap.v1"),
    SWARLYX("swarlyx-vault.db", "app.vidxtube.vault.swarlyx.wrap.v1"),
    LEGACY("vidxtube-local.db", "app.vidxtube.vault.legacy.wrap.v1")
}

class VaultKeyUnavailableException(message: String, cause: Throwable? = null) :
    IllegalStateException(message, cause)

object VaultKeyManager {
    private const val KEYSTORE = "AndroidKeyStore"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val FORMAT_MAGIC = 0x56584B31 // VXK1
    private const val FORMAT_VERSION = 1
    private const val KEY_BYTES = 32
    private const val GCM_TAG_BITS = 128
    private const val IV_BYTES = 12
    private val lock = Any()
    private val random = SecureRandom()

    /**
     * Returns a fresh byte array for SQLCipher. Callers should clear it after
     * the SQLCipher helper factory has consumed it.
     */
    fun getOrCreatePassphrase(context: Context, vault: VaultId): ByteArray =
        synchronized(lock) {
            val app = context.applicationContext
            val directory = File(app.noBackupFilesDir, "vault-keys")
            if (!directory.exists() && !directory.mkdirs()) {
                throw VaultKeyUnavailableException("Cannot create protected vault-key directory")
            }
            val envelope = AtomicFile(File(directory, "${vault.name.lowercase()}.key"))
            if (envelope.baseFile.exists()) {
                return@synchronized unwrap(vault, envelope.readFully())
            }

            val database = app.getDatabasePath(vault.databaseName)
            val databaseOrSidecarExists = database.exists() ||
                File(database.path + "-wal").exists() ||
                File(database.path + "-shm").exists()
            if (databaseOrSidecarExists) {
                throw VaultKeyUnavailableException(
                    "The ${vault.name} database exists but its key envelope is missing; refusing to replace its key"
                )
            }

            val dataKey = ByteArray(KEY_BYTES).also(random::nextBytes)
            try {
                val wrapped = wrap(vault, dataKey)
                var stream: java.io.FileOutputStream? = null
                try {
                    stream = envelope.startWrite()
                    stream.write(wrapped)
                    envelope.finishWrite(stream)
                    stream = null
                } catch (failure: Throwable) {
                    if (stream != null) envelope.failWrite(stream)
                    throw failure
                }
                dataKey.copyOf()
            } catch (failure: Throwable) {
                dataKey.fill(0)
                throw VaultKeyUnavailableException("Unable to protect the ${vault.name} database key", failure)
            } finally {
                dataKey.fill(0)
            }
        }

    private fun wrap(vault: VaultId, dataKey: ByteArray): ByteArray {
        val wrappingKey = getOrCreateWrappingKey(vault)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, wrappingKey)
        cipher.updateAAD(aad(vault))
        val encrypted = cipher.doFinal(dataKey)
        return ByteArrayOutputStream().use { bytes ->
            DataOutputStream(bytes).use { output ->
                output.writeInt(FORMAT_MAGIC)
                output.writeInt(FORMAT_VERSION)
                output.writeInt(cipher.iv.size)
                output.write(cipher.iv)
                output.writeInt(encrypted.size)
                output.write(encrypted)
            }
            bytes.toByteArray()
        }
    }

    private fun unwrap(vault: VaultId, encoded: ByteArray): ByteArray {
        try {
            val input = DataInputStream(ByteArrayInputStream(encoded))
            if (input.readInt() != FORMAT_MAGIC || input.readInt() != FORMAT_VERSION) {
                throw VaultKeyUnavailableException("Unsupported ${vault.name} key-envelope format")
            }
            val ivLength = input.readInt()
            if (ivLength != IV_BYTES) throw VaultKeyUnavailableException("Invalid key-envelope IV")
            val iv = ByteArray(ivLength).also(input::readFully)
            val encryptedLength = input.readInt()
            if (encryptedLength != KEY_BYTES + GCM_TAG_BITS / 8 || encryptedLength > input.available()) {
                throw VaultKeyUnavailableException("Invalid wrapped-key length")
            }
            val encrypted = ByteArray(encryptedLength).also(input::readFully)
            if (input.available() != 0) throw VaultKeyUnavailableException("Unexpected key-envelope trailing data")
            val key = loadWrappingKey(vault)
                ?: throw VaultKeyUnavailableException("The ${vault.name} Keystore wrapping key is unavailable")
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.updateAAD(aad(vault))
            return cipher.doFinal(encrypted).also {
                if (it.size != KEY_BYTES) {
                    it.fill(0)
                    throw VaultKeyUnavailableException("Invalid unwrapped ${vault.name} key length")
                }
            }
        } catch (failure: VaultKeyUnavailableException) {
            throw failure
        } catch (failure: Throwable) {
            throw VaultKeyUnavailableException(
                "Cannot unlock the existing ${vault.name} database; its key was not replaced",
                failure
            )
        }
    }

    private fun getOrCreateWrappingKey(vault: VaultId): SecretKey =
        loadWrappingKey(vault) ?: run {
            val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
            generator.init(
                KeyGenParameterSpec.Builder(
                    vault.keyAlias,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .setRandomizedEncryptionRequired(true)
                    .build()
            )
            generator.generateKey()
        }

    private fun loadWrappingKey(vault: VaultId): SecretKey? {
        val store = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        return if (store.containsAlias(vault.keyAlias)) {
            store.getKey(vault.keyAlias, null) as? SecretKey
        } else null
    }

    private fun aad(vault: VaultId): ByteArray =
        "VidXtube:${vault.name}:vault-key-envelope:v1".toByteArray(Charsets.UTF_8)
}
