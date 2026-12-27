package app.vidxtube.core.sabr.media

import app.vidxtube.core.sabr.protocol.DecodedMediaEnd
import app.vidxtube.core.sabr.protocol.DecodedMediaHeader
import app.vidxtube.core.sabr.protocol.MediaEndMetadata
import app.vidxtube.core.sabr.protocol.MediaHeaderMetadata
import app.vidxtube.core.sabr.protocol.OpaqueUmpPart
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SabrSegmentCollectorTest {
    @Test fun reassemblesMediaChunksAndReportsDeclaredLength() {
        val collector = SabrSegmentCollector()
        collector.accept(DecodedMediaHeader(MediaHeaderMetadata(headerId = 7, segmentLengthBytes = 4)))
        collector.accept(OpaqueUmpPart(21, byteArrayOf(7, 1, 2)))
        collector.accept(OpaqueUmpPart(21, byteArrayOf(7, 3, 4)))
        val result = collector.accept(DecodedMediaEnd(MediaEndMetadata(7, byteArrayOf())))
        assertArrayEquals(byteArrayOf(1, 2, 3, 4), result?.data)
        assertEquals(7, result?.header?.headerId)
        assertTrue(result?.declaredLengthMatches == true)
        assertEquals(0, collector.bufferedByteCount())
    }

    @Test fun supportsInterleavedSegments() {
        val collector = SabrSegmentCollector()
        collector.begin(MediaHeaderMetadata(headerId = 1))
        collector.begin(MediaHeaderMetadata(headerId = 2))
        collector.appendMedia(byteArrayOf(1, 10))
        collector.appendMedia(byteArrayOf(2, 20))
        collector.appendMedia(byteArrayOf(1, 11))
        assertArrayEquals(byteArrayOf(20), collector.complete(2).data)
        assertArrayEquals(byteArrayOf(10, 11), collector.complete(1).data)
        collector.finish()
    }

    @Test fun acceptsEmptySegments() {
        val collector = SabrSegmentCollector()
        collector.begin(MediaHeaderMetadata(headerId = 0, segmentLengthBytes = 0))
        val segment = collector.complete(0)
        assertArrayEquals(byteArrayOf(), segment.data)
        assertTrue(segment.declaredLengthMatches == true)
    }

    @Test fun rejectsMalformedIdsAndOrphanMedia() {
        val collector = SabrSegmentCollector()
        assertThrows(IllegalArgumentException::class.java) { collector.begin(MediaHeaderMetadata(headerId = null)) }
        assertThrows(IllegalArgumentException::class.java) { collector.begin(MediaHeaderMetadata(headerId = 256)) }
        assertThrows(IllegalArgumentException::class.java) { collector.appendMedia(byteArrayOf()) }
        assertThrows(IllegalArgumentException::class.java) { collector.appendMedia(byteArrayOf(1, 2)) }
        assertThrows(IllegalArgumentException::class.java) { collector.complete(1) }
    }

    @Test fun enforcesPerSegmentAggregateAndActiveSegmentLimits() {
        val collector = SabrSegmentCollector(maxSegmentBytes = 4, maxBufferedBytes = 4, maxActiveSegments = 1)
        collector.begin(MediaHeaderMetadata(headerId = 1))
        assertThrows(IllegalArgumentException::class.java) { collector.begin(MediaHeaderMetadata(headerId = 2)) }
        collector.appendMedia(byteArrayOf(1, 1, 2, 3))
        assertThrows(IllegalArgumentException::class.java) { collector.appendMedia(byteArrayOf(1, 4, 5)) }
        assertEquals(3, collector.bufferedByteCount())
        collector.reset()
        assertEquals(0, collector.activeSegmentCount())
        assertEquals(0, collector.bufferedByteCount())
    }

    @Test fun finishRejectsIncompleteSegmentsAndResetAllowsReuse() {
        val collector = SabrSegmentCollector()
        collector.begin(MediaHeaderMetadata(headerId = 1))
        collector.appendMedia(byteArrayOf(1, 9))
        assertThrows(IllegalStateException::class.java) { collector.finish() }
        collector.reset()
        collector.finish()
    }

    @Test fun reportsDeclaredLengthMismatchWithoutChangingPayload() {
        val collector = SabrSegmentCollector()
        collector.begin(MediaHeaderMetadata(headerId = 3, segmentLengthBytes = 5))
        collector.appendMedia(byteArrayOf(3, 1, 2))
        val result = collector.complete(3)
        assertArrayEquals(byteArrayOf(1, 2), result.data)
        assertFalse(result.declaredLengthMatches ?: true)
    }
}
