package app.vidxtube.core.sabr.session

import app.vidxtube.core.network.UmpPart
import app.vidxtube.core.network.UmpPartWriter
import app.vidxtube.core.sabr.media.SabrUmpResponseProcessor
import java.io.ByteArrayInputStream
import java.io.InterruptedIOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SabrResponseStreamPumpTest {
    @Test fun incrementallyConsumesChunkedUmpAndReturnsControlParts() {
        val encoded = UmpPartWriter.encodeAll(listOf(
            UmpPart(999, byteArrayOf(1, 2)),
            UmpPart(998, byteArrayOf(3))
        ))
        val result = SabrResponseStreamPump.consume(
            ByteArrayInputStream(encoded), SabrUmpResponseProcessor(), readBufferBytes = 2
        )
        assertEquals(encoded.size.toLong(), result.bytesRead)
        assertEquals(listOf(999, 998), result.controlParts.map { it.typeId })
        assertTrue(result.completedSegments.isEmpty())
    }

    @Test fun rejectsResponseThatExceedsTotalByteLimit() {
        val encoded = UmpPartWriter.encode(UmpPart(999, ByteArray(20)))
        assertThrows(IllegalArgumentException::class.java) {
            SabrResponseStreamPump.consume(
                ByteArrayInputStream(encoded), SabrUmpResponseProcessor(),
                maxResponseBytes = encoded.size.toLong() - 1L
            )
        }
    }

    @Test fun rejectsTruncatedUmpAtEndOfStream() {
        assertThrows(IllegalStateException::class.java) {
            SabrResponseStreamPump.consume(
                ByteArrayInputStream(byteArrayOf(20, 4, 8)),
                SabrUmpResponseProcessor()
            )
        }
    }

    @Test fun observesCancellationBetweenReads() {
        assertThrows(InterruptedIOException::class.java) {
            SabrResponseStreamPump.consume(
                ByteArrayInputStream(UmpPartWriter.encode(UmpPart(999, byteArrayOf(1)))),
                SabrUmpResponseProcessor(),
                isCancelled = { true }
            )
        }
    }
}
