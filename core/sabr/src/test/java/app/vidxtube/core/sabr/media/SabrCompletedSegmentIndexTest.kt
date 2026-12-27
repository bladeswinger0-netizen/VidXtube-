package app.vidxtube.core.sabr.media

import app.vidxtube.core.sabr.protocol.MediaHeaderMetadata
import app.vidxtube.core.sabr.protocol.SabrFormatId
import org.junit.Assert.*
import org.junit.Test

class SabrCompletedSegmentIndexTest {
    private fun segment(itag: Int, start: Long, duration: Long, init: Boolean = false) =
        CompletedSabrSegment(
            header = MediaHeaderMetadata(
                formatId = SabrFormatId(itag = itag),
                startMs = start,
                durationMs = duration,
                isInitializationSegment = init
            ),
            data = byteArrayOf(1),
            declaredLengthBytes = 1,
            declaredLengthMatches = true
        )

    @Test fun readaheadUsesOnlyCompletedContiguousSegments() {
        val index = SabrCompletedSegmentIndex()
        assertTrue(index.record(segment(140, 0, 4000)))
        assertTrue(index.record(segment(140, 4000, 3000)))
        assertEquals(7000L, index.readaheadMs(140, 0))
        assertEquals(5000L, index.readaheadMs(140, 2000))
        assertNull(index.readaheadMs(140, 8000))
    }

    @Test fun gapsAndOtherFormatsDoNotInflateReadahead() {
        val index = SabrCompletedSegmentIndex()
        index.record(segment(140, 0, 2000))
        index.record(segment(140, 3000, 2000))
        index.record(segment(137, 0, 9000))
        assertEquals(2000L, index.readaheadMs(140, 0))
        assertNull(index.readaheadMs(140, 2500))
        assertEquals(9000L, index.readaheadMs(137, 0))
    }

    @Test fun ignoresInitializationAndIncompleteTimelineAndCanReset() {
        val index = SabrCompletedSegmentIndex()
        assertFalse(index.record(segment(140, 0, 1000, init = true)))
        assertFalse(index.record(CompletedSabrSegment(
            MediaHeaderMetadata(formatId = SabrFormatId(itag = 140), startMs = 0),
            byteArrayOf(1), 1, true
        )))
        assertEquals(0, index.size())
        index.record(segment(140, 0, 1000))
        index.clear()
        assertNull(index.readaheadMs(140, 0))
    }

    @Test fun evictsOldestCompletedMediaInsteadOfFailingLongSessions() {
        val index = SabrCompletedSegmentIndex(maxEntries = 2)
        assertTrue(index.record(segment(140, 0, 1000)))
        assertTrue(index.record(segment(140, 1000, 1000)))
        assertTrue(index.record(segment(140, 2000, 1000)))
        assertEquals(2, index.size())
        assertNull(index.readaheadMs(140, 0))
        assertEquals(2000L, index.readaheadMs(140, 1000))
    }

    @Test fun duplicateIntervalIsIgnoredEvenAtCapacity() {
        val index = SabrCompletedSegmentIndex(maxEntries = 1)
        assertTrue(index.record(segment(140, 0, 1000)))
        assertFalse(index.record(segment(140, 0, 1000)))
        assertEquals(1, index.size())
    }
}
