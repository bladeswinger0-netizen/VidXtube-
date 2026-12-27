package app.vidxtube.core.sabr.media

import app.vidxtube.core.model.SabrPlaybackFormat
import app.vidxtube.core.network.UmpPart
import app.vidxtube.core.network.UmpPartWriter
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
        assertEquals(listOf(4), snapshot.contexts.contextsToSend.map { it.type })
        assertEquals(listOf(3), snapshot.contexts.unsentContextTypes)
        processor.finish()
    }


    @Test fun capturesPassiveNextRequestAndCancellationPolicies() {
        val processor = SabrUmpResponseProcessor()
        val response = UmpPartWriter.encodeAll(listOf(
            // NextRequestPolicy: audio readahead=12000, cookie=[1,2], videoId="v", initial=true.
            UmpPart(35, byteArrayOf(0x08, 0xE0.toByte(), 0x5D, 0x3A, 0x02, 0x01, 0x02,
                0x42, 0x01, 0x76, 0x48, 0x01)),
            // RequestCancellationPolicy: interval=1000, no-data timeout=8000.
            UmpPart(53, byteArrayOf(0x08, 0xE8.toByte(), 0x07, 0x18, 0xC0.toByte(), 0x3E))
        ))
        val batch = processor.feed(response)
        assertTrue(batch.controlParts.isEmpty())
        val policies = processor.snapshotForNextRequest().policies
        assertEquals(12_000, policies.nextRequest!!.targetAudioReadaheadMs)
        assertEquals("v", policies.nextRequest!!.videoId)
        assertEquals(true, policies.nextRequest!!.sendInitialSabrRequest)
        assertEquals(1_000, policies.cancellation!!.policyEnforcementIntervalMs)
        assertEquals(8_000, policies.cancellation!!.noDataTimeoutMs)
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

    @Test fun resetClearsFramingMediaAndSessionPolicyState() {
        val processor = SabrUmpResponseProcessor()
        processor.feed(
            UmpPartWriter.encodeAll(listOf(
                UmpPart(20, byteArrayOf(0x08, 0x01)),
                UmpPart(21, byteArrayOf(1, 99)),
                UmpPart(57, byteArrayOf(0x08, 0x03, 0x1a, 0x01, 0x09, 0x20, 0x01))
            ))
        )
        assertEquals(listOf(3), processor.snapshotForNextRequest().contexts.contextsToSend.map { it.type })
        processor.feed(UmpPartWriter.encode(UmpPart(35, byteArrayOf(0x08, 0x01))))
        assertEquals(1, processor.snapshotForNextRequest().policies.nextRequest!!.targetAudioReadaheadMs)
        processor.reset()
        assertEquals(0, processor.bufferedFrameByteCount())
        assertEquals(0, processor.bufferedMediaByteCount())
        assertTrue(processor.snapshotForNextRequest().contexts.contextsToSend.isEmpty())
        assertNull(processor.snapshotForNextRequest().policies.nextRequest)
        assertNull(processor.snapshotForNextRequest().policies.cancellation)
        processor.finish()
    }
    @Test fun abortingTransportClearsPartialResponseAndRejectsStaleAbort() {
        val processor = SabrUmpResponseProcessor()
        val first = processor.beginTransportRequest()
        processor.feed(UmpPartWriter.encodeAll(listOf(
            UmpPart(57, byteArrayOf(0x08, 0x03, 0x1a, 0x01, 0x09, 0x20, 0x01)),
            UmpPart(20, byteArrayOf(0x08, 0x01)),
            UmpPart(21, byteArrayOf(1, 99))
        )))
        assertTrue(processor.abortTransportRequest(first))
        assertEquals(0, processor.bufferedFrameByteCount())
        assertEquals(0, processor.bufferedMediaByteCount())
        assertTrue(processor.snapshotForNextRequest().contexts.contextsToSend.isEmpty())

        val second = processor.beginTransportRequest()
        assertTrue(!processor.abortTransportRequest(first))
        assertTrue(processor.isCurrentTransportRequest(second))
        val fresh = processor.feed(UmpPartWriter.encodeAll(listOf(
            UmpPart(20, byteArrayOf(0x08, 0x02)),
            UmpPart(21, byteArrayOf(2, 7, 8)),
            UmpPart(22, byteArrayOf(2))
        )))
        assertEquals(1, fresh.completedSegments.size)
        assertArrayEquals(byteArrayOf(7, 8), fresh.completedSegments.single().data)
        assertTrue(processor.completeTransportRequest(second))
        processor.finish()
    }

    @Test fun attachesMatchingFormatInitializationToCompletedMedia() {
        val response = UmpPartWriter.encodeAll(listOf(
            // FORMAT_INITIALIZATION_METADATA: format_id.itag=137, mime_type=video/mp4.
            UmpPart(42, byteArrayOf(
                0x12, 0x03, 0x08, 0x89.toByte(), 0x01,
                0x2A, 0x09, 0x76, 0x69, 0x64, 0x65, 0x6F, 0x2F, 0x6D, 0x70, 0x34
            )),
            // MEDIA_HEADER: header_id=7, format_id.itag=137.
            UmpPart(20, byteArrayOf(0x08, 0x07, 0x6A, 0x03, 0x08, 0x89.toByte(), 0x01)),
            UmpPart(21, byteArrayOf(7, 1, 2, 3)),
            UmpPart(22, byteArrayOf(7))
        ))
        val processor = SabrUmpResponseProcessor()
        val batch = processor.feed(response)
        processor.finish()
        assertEquals(1, batch.completedSegments.size)
        assertEquals("video/mp4", batch.completedSegments.single().initialization?.mimeType)
        assertEquals(137, batch.completedSegments.single().header.formatId?.itag)
        assertEquals(1, processor.snapshotForNextRequest().formatInitializations.entries.size)
    }


    @Test fun bindsMediaHeadersAndFormatInitializationToExpectedVideo() {
        val activeVideo = "abcdefghijk"
        val otherVideo = "mnopqrstuvw"
        fun mediaHeader(videoId: String) = byteArrayOf(
            0x08, 0x07, 0x12, 0x0b
        ) + videoId.toByteArray(Charsets.UTF_8)
        fun formatInitialization(videoId: String) = byteArrayOf(
            0x0a, 0x0b
        ) + videoId.toByteArray(Charsets.UTF_8)

        val matching = SabrUmpResponseProcessor(expectedVideoId = activeVideo)
        matching.feed(UmpPartWriter.encodeAll(listOf(
            UmpPart(42, formatInitialization(activeVideo)),
            UmpPart(20, mediaHeader(activeVideo)),
            UmpPart(21, byteArrayOf(7, 1, 2)),
            UmpPart(22, byteArrayOf(7))
        )))
        matching.finish()

        val wrongHeader = SabrUmpResponseProcessor(expectedVideoId = activeVideo)
        assertThrows(IllegalArgumentException::class.java) {
            wrongHeader.feed(UmpPartWriter.encode(UmpPart(20, mediaHeader(otherVideo))))
        }

        val wrongInitialization = SabrUmpResponseProcessor(expectedVideoId = activeVideo)
        assertThrows(IllegalArgumentException::class.java) {
            wrongInitialization.feed(UmpPartWriter.encode(UmpPart(42, formatInitialization(otherVideo))))
        }

        assertThrows(IllegalArgumentException::class.java) {
            SabrUmpResponseProcessor(expectedVideoId = "not-a-video-id")
        }
    }


    @Test fun bindsProcessorOnceAndRejectsCrossVideoReuse() {
        val processor = SabrUmpResponseProcessor()
        processor.bindToVideo("abcdefghijk")
        processor.bindToVideo("abcdefghijk")
        assertEquals("abcdefghijk", processor.boundVideoId())
        assertThrows(IllegalArgumentException::class.java) {
            processor.bindToVideo("mnopqrstuvw")
        }
        assertEquals("abcdefghijk", processor.boundVideoId())
        assertThrows(IllegalArgumentException::class.java) {
            processor.bindToVideo("short")
        }
    }

}
