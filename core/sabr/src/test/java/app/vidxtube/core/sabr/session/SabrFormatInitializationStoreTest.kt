package app.vidxtube.core.sabr.session

import app.vidxtube.core.sabr.protocol.FormatInitializationMetadata
import app.vidxtube.core.sabr.protocol.SabrFormatId
import org.junit.Assert.*
import org.junit.Test

class SabrFormatInitializationStoreTest {
    @Test fun matchesFullFormatIdentityAndCopiesOpaqueBytes() {
        val store = SabrFormatInitializationStore()
        val source = byteArrayOf(1, 2, 3)
        assertTrue(store.accept(FormatInitializationMetadata(formatId = SabrFormatId(137, 99, "x"), mimeType = "video/mp4", formatStream = source)))
        source[0] = 9
        assertArrayEquals(byteArrayOf(1, 2, 3), store.find(SabrFormatId(137, 99, "x"))!!.formatStream)
        assertNull(store.find(SabrFormatId(137, 100, "x")))
        assertNull(store.find(SabrFormatId(137, 99, "different")))
        val returned = store.find(SabrFormatId(137, 99, "x"))!!.formatStream!!
        returned[1] = 8
        assertArrayEquals(byteArrayOf(1, 2, 3), store.find(SabrFormatId(137, 99, "x"))!!.formatStream)
    }

    @Test fun replacesEntryWithoutLeakingAggregateAccounting() {
        val store = SabrFormatInitializationStore()
        store.accept(FormatInitializationMetadata(formatId = SabrFormatId(140), formatStream = ByteArray(10)))
        store.accept(FormatInitializationMetadata(formatId = SabrFormatId(140), formatStream = ByteArray(4)))
        assertEquals(1, store.size())
        assertEquals(4, store.opaqueByteCount())
    }

    @Test fun rejectsOversizedEntriesAndEntryCount() {
        val store = SabrFormatInitializationStore(maxEntries = 1, maxEntryBytes = 4, maxTotalBytes = 4)
        assertThrows(IllegalArgumentException::class.java) {
            store.accept(FormatInitializationMetadata(formatId = SabrFormatId(1), formatStream = ByteArray(5)))
        }
        store.accept(FormatInitializationMetadata(formatId = SabrFormatId(1)))
        assertThrows(IllegalArgumentException::class.java) {
            store.accept(FormatInitializationMetadata(formatId = SabrFormatId(2)))
        }
    }

    @Test fun clearDropsAllInitializationState() {
        val store = SabrFormatInitializationStore()
        store.accept(FormatInitializationMetadata(formatId = SabrFormatId(137), formatStream = byteArrayOf(1)))
        store.clear()
        assertEquals(0, store.size())
        assertEquals(0, store.opaqueByteCount())
        assertNull(store.find(SabrFormatId(137)))
    }
}
