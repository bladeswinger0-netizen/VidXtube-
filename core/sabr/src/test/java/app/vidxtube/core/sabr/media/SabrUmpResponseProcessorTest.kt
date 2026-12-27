package app.vidxtube.core.sabr.media

import app.vidxtube.core.network.UmpPart
import app.vidxtube.core.network.UmpPartWriter
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SabrUmpResponseProcessorTest {
    @Test fun processesChunkedResponseIntoCompleteMediaSegment() {
        val response = UmpPartWriter.encodeAll(
            listOf(
                UmpPart(20, byteArrayOf(0x08, 0x07)),
                UmpPart(21, byteArrayOf(7, 10, 11)),
                UmpPart(21, byteArrayOf(7, 12)),
                UmpPart(22, byteArrayOf(7))
            )
        )
        val processor = SabrUmpResponseProcessor()
        val batches = response.asList().chunked(2).map { processor.feed(it.toByteArray()) }
        processor.finish()
        val segments = batches.flatMap { it.completedSegments }
        assertEquals(1, segments.size)
        assertEquals(7, segments.single().header.headerId)
        assertArrayEquals(byteArrayOf(10, 11, 12), segments.single().data)
        assertTrue(batches.all { it.controlParts.isEmpty() })
        assertEquals(0, processor.bufferedMediaByteCount())
    }

    @Test fun returnsUnknownControlPartsToHigherLayer() {
        val processor = SabrUmpResponseProcessor()
        val batch = processor.feed(UmpPartWriter.encode(UmpPart(999, byteArrayOf(4, 5))))
        assertEquals(1, batch.controlParts.size)
        assertEquals(999, batch.controlParts.single().typeId)
        processor.finish()
    }

    @Test fun appliesContextPartsAndExposesNextRequestSnapshot() {
        val processor = SabrUmpResponseProcessor()
        val response = UmpPartWriter.encodeAll(listOf(
            // Type 3 is stored and active by default; type 4 is stored but initially inactive.
            UmpPart(57, byteArrayOf(0x08, 0x03, 0x1a, 0x01, 0x09, 0x20, 0x01)),
            UmpPart(57, byteArrayOf(0x08, 0x04, 0x1a, 0x01, 0x08)),
            // Activate type 4 and stop type 3, in upstream policy order.
            UmpPart(59, byteArrayOf(0x08, 0x04, 0x10, 0x03))
        ))
        val batch = processor.feed(response)
        assertTrue(batch.controlParts.isEmpty())
        val snapshot = processor.snapshotForNextRequest()
        assertEquals(listOf(4), snapshot.contextsToSend.map { it.type })
        assertEquals(listOf(3), snapshot.unsentContextTypes)
        processor.finish()
    }

    @Test fun rejectsIncompleteFrameAndIncompleteSegmentAtEof() {
        val truncatedFrame = SabrUmpResponseProcessor()
        truncatedFrame.feed(byteArrayOf(20, 3, 8))
        assertThrows(IllegalStateException::class.java) { truncatedFrame.finish() }

        val incompleteSegment = SabrUmpResponseProcessor()
        incompleteSegment.feed(
            UmpPartWriter.encodeAll(listOf(UmpPart(20, byteArrayOf(0x08, 0x01)), UmpPart(21, byteArrayOf(1, 99))))
        )
        assertThrows(IllegalStateException::class.java) { incompleteSegment.finish() }
    }

    @Test fun resetClearsFramingAndMediaState() {
        val processor = SabrUmpResponseProcessor()
        processor.feed(
            UmpPartWriter.encodeAll(listOf(
                UmpPart(20, byteArrayOf(0x08, 0x01)),
                UmpPart(21, byteArrayOf(1, 99)),
                UmpPart(57, byteArrayOf(0x08, 0x03, 0x1a, 0x01, 0x09, 0x20, 0x01))
            ))
        )
        assertEquals(listOf(3), processor.snapshotForNextRequest().contextsToSend.map { it.type })
        processor.reset()
        assertEquals(0, processor.bufferedFrameByteCount())
        assertEquals(0, processor.bufferedMediaByteCount())
        assertTrue(processor.snapshotForNextRequest().contextsToSend.isEmpty())
        processor.finish()
    }
}
