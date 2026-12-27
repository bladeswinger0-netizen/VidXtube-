package app.vidxtube.core.network

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class UmpPartWriterTest {
    @Test fun roundTripsEveryCompactIntegerWidthBoundary() {
        val values = listOf(0, 127, 128, 16_383, 16_384, 2_097_151, 2_097_152, 268_435_455, 268_435_456, Int.MAX_VALUE)
        val reader = UmpFrameReader()
        val decoded = reader.feed(UmpPartWriter.encodeAll(values.map { UmpPart(it, byteArrayOf()) }))
        reader.finish()
        assertEquals(values, decoded.map { it.type })
        decoded.forEach { assertArrayEquals(byteArrayOf(), it.payload) }
    }

    @Test fun roundTripsMultiplePartsAndBinaryPayloadsAcrossChunks() {
        val expected = listOf(
            UmpPart(20, byteArrayOf(0, 1, -1, 127)),
            UmpPart(21, ByteArray(512) { (it % 251).toByte() }),
            UmpPart(999, byteArrayOf())
        )
        val reader = UmpFrameReader()
        val encoded = UmpPartWriter.encodeAll(expected)
        val actual = encoded.asList().chunked(17).flatMap { reader.feed(it.toByteArray()) }
        reader.finish()
        assertEquals(expected.size, actual.size)
        expected.zip(actual).forEach { (left, right) ->
            assertEquals(left.type, right.type)
            assertArrayEquals(left.payload, right.payload)
        }
    }

    @Test fun rejectsNegativeTypesAndOversizedParts() {
        assertThrows(IllegalArgumentException::class.java) { UmpPartWriter.encode(UmpPart(-1, byteArrayOf())) }
        assertThrows(IllegalArgumentException::class.java) {
            UmpPartWriter.encode(UmpPart(1, byteArrayOf(1, 2)), maxPartBytes = 1)
        }
    }

    @Test fun rejectsAggregateMessageLimit() {
        assertThrows(IllegalArgumentException::class.java) {
            UmpPartWriter.encodeAll(listOf(UmpPart(1, byteArrayOf(1, 2, 3))), maxTotalBytes = 4)
        }
    }
}
