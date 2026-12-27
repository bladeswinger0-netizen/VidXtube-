package app.vidxtube.core.sabr.media

import app.vidxtube.core.sabr.protocol.MediaHeaderMetadata
import app.vidxtube.core.sabr.protocol.SabrFormatId
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

class SabrSegmentPipeTest {
    private fun segment(bytes: ByteArray, itag: Int = 140) = CompletedSabrSegment(
        header = MediaHeaderMetadata(headerId = 1, formatId = SabrFormatId(itag = itag)),
        data = bytes,
        declaredLengthBytes = bytes.size.toLong(),
        declaredLengthMatches = true
    )

    @Test fun transfersSegmentsAndAccountsForConsumerHeldBytes() {
        val pipe = SabrSegmentPipe(maxBufferedBytes = 8, maxQueuedSegments = 2)
        assertTrue(pipe.offer(segment(byteArrayOf(1, 2, 3))))
        val first = pipe.take()!!
        assertEquals(3L, pipe.bufferedByteCount())
        assertArrayEquals(byteArrayOf(1, 2, 3), first.data)
        pipe.release(first)
        assertEquals(0L, pipe.bufferedByteCount())
        pipe.finish()
        assertNull(pipe.take())
    }

    @Test fun filtersUnselectedFormatWithoutQueueing() {
        val pipe = SabrSegmentPipe(SabrFormatId(itag = 140))
        assertFalse(pipe.offer(segment(byteArrayOf(1), itag = 137)))
        assertEquals(0, pipe.queuedSegmentCount())
        assertTrue(pipe.offer(segment(byteArrayOf(2), itag = 140)))
    }

    @Test fun producerBackpressureResumesAfterConsumerReleasesSegment() {
        val pipe = SabrSegmentPipe(maxBufferedBytes = 4, maxQueuedSegments = 2)
        assertTrue(pipe.offer(segment(byteArrayOf(1, 2, 3, 4))))
        val started = CountDownLatch(1)
        val completed = CountDownLatch(1)
        val producer = thread {
            started.countDown()
            pipe.offer(segment(byteArrayOf(5, 6, 7, 8)))
            completed.countDown()
        }
        assertTrue(started.await(1, TimeUnit.SECONDS))
        assertFalse(completed.await(100, TimeUnit.MILLISECONDS))
        val first = pipe.take()!!
        pipe.release(first)
        assertTrue(completed.await(1, TimeUnit.SECONDS))
        producer.join(1000)
        assertEquals(1, pipe.queuedSegmentCount())
    }

    @Test fun cancellationUnblocksWaitingProducerAndConsumer() {
        val pipe = SabrSegmentPipe(maxBufferedBytes = 1, maxQueuedSegments = 1)
        assertTrue(pipe.offer(segment(byteArrayOf(1))))
        val producerDone = CountDownLatch(1)
        val producer = thread {
            try { pipe.offer(segment(byteArrayOf(2))) } catch (_: IOException) { }
            producerDone.countDown()
        }
        pipe.cancel()
        assertTrue(producerDone.await(1, TimeUnit.SECONDS))
        producer.join(1000)
        try {
            pipe.take()
            throw AssertionError("Expected cancellation")
        } catch (_: IOException) { }
    }

    @Test fun detachedMedia3ConsumerCanReattachWithoutLosingQueuedSegments() {
        val pipe = SabrSegmentPipe()
        assertTrue(pipe.offer(segment(byteArrayOf(1, 2))))
        pipe.attachConsumer()
        val first = pipe.takeForConsumer()!!
        assertArrayEquals(byteArrayOf(1, 2), first.data)
        pipe.release(first)
        pipe.detachConsumer()

        assertTrue(pipe.offer(segment(byteArrayOf(3, 4))))
        try {
            pipe.takeForConsumer()
            throw AssertionError("Detached consumer must not read")
        } catch (_: IOException) { }

        pipe.attachConsumer()
        assertArrayEquals(byteArrayOf(3, 4), pipe.takeForConsumer()!!.data)
        pipe.detachConsumer()
        pipe.finish()
    }

    @Test fun detachingConsumerUnblocksItsWaitingRead() {
        val pipe = SabrSegmentPipe()
        pipe.attachConsumer()
        val started = CountDownLatch(1)
        val finished = CountDownLatch(1)
        val consumer = thread {
            started.countDown()
            try {
                pipe.takeForConsumer()
                throw AssertionError("Detached read should fail")
            } catch (_: IOException) {
                finished.countDown()
            }
        }
        assertTrue(started.await(1, TimeUnit.SECONDS))
        pipe.detachConsumer()
        assertTrue(finished.await(1, TimeUnit.SECONDS))
        consumer.join(1000)
    }

    @Test fun producerFailureIsPropagatedAfterQueuedSegmentsDrain() {
        val pipe = SabrSegmentPipe()
        assertTrue(pipe.offer(segment(byteArrayOf(9))))
        pipe.fail(IOException("network failed"))
        assertArrayEquals(byteArrayOf(9), pipe.take()!!.data)
        try {
            pipe.take()
            throw AssertionError("Expected producer failure")
        } catch (error: IOException) {
            assertEquals("SABR media producer failed", error.message)
        }
    }
}
