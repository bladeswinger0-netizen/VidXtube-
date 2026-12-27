package app.vidxtube.core.sabr.media

import app.vidxtube.core.sabr.protocol.MediaHeaderMetadata
import app.vidxtube.core.sabr.protocol.SabrFormatId
import org.junit.Assert.*
import org.junit.Test

class SabrSegmentIndexTest {
    @Test fun resolvesSeekOnlyAgainstObservedSegmentsAndExactFormat() {
        val index = SabrSegmentIndex(); val format = SabrFormatId(137, 55, "x")
        assertTrue(index.record(MediaHeaderMetadata(formatId=format, segmentNum=1, startMs=0, durationMs=4000)))
        assertTrue(index.record(MediaHeaderMetadata(formatId=format, segmentNum=2, startMs=4000, durationMs=4000)))
        assertEquals(1500L, index.resolveSeek(1500, format)?.offsetWithinSegmentMs)
        assertEquals(2000L, index.resolveSeek(6000, format)?.offsetWithinSegmentMs)
        assertNull(index.resolveSeek(6000, SabrFormatId(137,56,"x"))); assertNull(index.resolveSeek(9000, format))
    }
    @Test fun ignoresIncompleteAndInitializationTimingAndCanReset() {
        val index = SabrSegmentIndex()
        assertFalse(index.record(MediaHeaderMetadata(startMs=0, durationMs=null)))
        assertTrue(index.record(MediaHeaderMetadata(segmentNum=0, startMs=0, durationMs=1000, isInitializationSegment=true)))
        assertNull(index.resolveSeek(100)); index.clear(); assertEquals(0, index.size())
    }
    @Test fun evictsOldestObservedSegmentWhenBoundedIndexIsFull() {
        val index = SabrSegmentIndex(maxEntries=1)
        assertTrue(index.record(MediaHeaderMetadata(segmentNum=1, startMs=0, durationMs=1000)))
        assertTrue(index.record(MediaHeaderMetadata(segmentNum=2, startMs=1000, durationMs=1000)))
        assertNull(index.resolveSeek(500))
        val seekPoint = index.resolveSeek(1500)
        assertNotNull(seekPoint)
        assertEquals(1000L, seekPoint!!.segment.startMs)
        assertEquals(500L, seekPoint.offsetWithinSegmentMs)
        assertEquals(1, index.size())
    }
}
