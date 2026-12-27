package app.vidxtube.core.sabr.session

import app.vidxtube.core.network.UmpPart
import app.vidxtube.core.network.UmpPartWriter
import app.vidxtube.core.sabr.media.SabrUmpResponseProcessor
import java.io.ByteArrayInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SabrResponseStreamPumpTest {
    @Test fun streamsCompletedSegmentsToConsumerWithoutAccumulatingBatch() {
        val response = UmpPartWriter.encodeAll(listOf(
            UmpPart(20, byteArrayOf(0x08, 0x07)),
            UmpPart(21, byteArrayOf(7, 10, 11)),
            UmpPart(22, byteArrayOf(7))
        ))
        val delivered = ArrayList<ByteArray>()
        val result = SabrResponseStreamPump.consume(
            input = ByteArrayInputStream(response),
            processor = SabrUmpResponseProcessor(),
            onSegment = { delivered += it.data.copyOf() }
        )
        assertEquals(1, delivered.size)
        assertTrue(delivered.single().contentEquals(byteArrayOf(10, 11)))
        assertTrue(result.completedSegments.isEmpty())
        assertEquals(response.size.toLong(), result.bytesRead)
    }
}
