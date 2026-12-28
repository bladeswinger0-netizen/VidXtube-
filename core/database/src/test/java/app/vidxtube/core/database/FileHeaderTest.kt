package app.vidxtube.core.database

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class FileHeaderTest {
    @Test fun recognizesPlainSqliteHeader() {
        val file = File.createTempFile("vidxtube-plain", ".db")
        try {
            file.writeBytes("SQLite format 3\u0000".toByteArray(Charsets.US_ASCII) + ByteArray(64))
            assertTrue(FileHeader.isPlainSqlite(file))
            assertFalse(FileHeader.isSqlCipher(file))
        } finally { file.delete() }
    }

    @Test fun doesNotTreatShortOrEmptyFilesAsCiphertext() {
        val file = File.createTempFile("vidxtube-empty", ".db")
        try {
            file.writeBytes(byteArrayOf(1, 2, 3))
            assertFalse(FileHeader.isSqlCipher(file))
            assertFalse(FileHeader.isPlainSqlite(file))
        } finally { file.delete() }
    }

    @Test fun recognizesNonSqliteHeaderAsCiphertextCandidate() {
        val file = File.createTempFile("vidxtube-cipher", ".db")
        try {
            file.writeBytes(ByteArray(128) { (it + 1).toByte() })
            assertTrue(FileHeader.isSqlCipher(file))
        } finally { file.delete() }
    }
}
