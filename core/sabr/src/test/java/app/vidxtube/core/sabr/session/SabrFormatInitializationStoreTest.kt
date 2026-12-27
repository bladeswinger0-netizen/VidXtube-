package app.vidxtube.core.sabr.session

import app.vidxtube.core.model.SabrPlaybackByteRange
import app.vidxtube.core.model.SabrPlaybackFormat
import app.vidxtube.core.sabr.protocol.FormatInitializationMetadata
import app.vidxtube.core.sabr.protocol.SabrByteRange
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

    @Test fun mergesExactUmpIdentityIntoManifestFormat() {
        val store = SabrFormatInitializationStore()
        store.accept(FormatInitializationMetadata(
            formatId = SabrFormatId(137, 99, "x"),
            endTimeMs = 90_000L,
            endSegmentNum = 42L,
            mimeType = "video/webm",
            initSegmentRange = SabrByteRange(start = 0, end = 499),
            indexRange = SabrByteRange(legacyStart = 500, legacyEnd = 699),
            endTimeTicks = 900_000L,
            endTimeTimescale = 10L,
            clipId = "clip"
        ))
        val manifest = SabrPlaybackFormat(
            itag = 137, mimeType = "video/mp4", codecs = "avc1", width = 1280,
            height = 720, bitrate = 1_000_000, audioTrackId = null, language = null,
            isDrc = false, lastModified = 99, xtags = "x"
        )
        val merged = store.mergeInto(listOf(manifest)).single()
        assertEquals("video/webm", merged.mimeType)
        assertEquals("avc1", merged.codecs)
        assertEquals(90_000L, merged.durationMs)
        assertEquals(42L, merged.endSegmentNum)
        assertEquals(SabrPlaybackByteRange(0, 499), merged.initializationRange)
        assertEquals(SabrPlaybackByteRange(500, 699), merged.indexRange)
        assertEquals(900_000L, merged.endTimeTicks)
        assertEquals(10L, merged.endTimeTimescale)
        assertEquals("clip", merged.clipId)
    }

    @Test fun appendsUmpOnlyFormatsAndDoesNotCrossMatchDifferentIdentity() {
        val store = SabrFormatInitializationStore()
        store.accept(FormatInitializationMetadata(formatId = SabrFormatId(140, 1, "a"), mimeType = "audio/mp4"))
        val manifest = SabrPlaybackFormat(
            itag = 140, mimeType = "audio/webm", codecs = null, width = null,
            height = null, bitrate = null, audioTrackId = null, language = null,
            isDrc = false, lastModified = 2, xtags = "b"
        )
        val merged = store.mergeInto(listOf(manifest))
        assertEquals(2, merged.size)
        assertEquals("audio/webm", merged[0].mimeType)
        assertEquals("audio/mp4", merged[1].mimeType)
        assertEquals(1L, merged[1].lastModified)
    }
}
