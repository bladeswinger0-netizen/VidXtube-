package app.vidxtube.core.sabr.protocol

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class UmpPartReaderTest {
    @Test
    fun decodesCompactIntegerWidthBoundaries() {
        listOf(0, 127, 128, 16_383, 16_384, 2_097_151, 2_097_152,
            268_435_455, 268_435_456, Int.MAX_VALUE).forEach { value ->
            val encoded = UmpPartReader.encodeInteger(value)
            val frame = encoded + UmpPartReader.encodeInteger(0)
            val part = UmpPartReader.readAll(frame).single()
            assertEquals(value, part.type)
            assertArrayEquals(byteArrayOf(), part.payload)
        }
    }

    @Test
    fun readsMultiplePartsAndPreservesBinaryPayload() {
        val payloadA = byteArrayOf(0, 1, 0xff.toByte(), 0x7f)
        val payloadB = "youtube".encodeToByteArray()
        val fixture = frame(1, payloadA) + frame(0x1234, payloadB)

        val parts = UmpPartReader.readAll(fixture)

        assertEquals(2, parts.size)
        assertEquals(1, parts[0].type)
        assertArrayEquals(payloadA, parts[0].payload)
        assertEquals(0x1234, parts[1].type)
        assertArrayEquals(payloadB, parts[1].payload)
    }

    @Test
    fun rejectsTruncatedTypeSizeAndPayload() {
        assertThrows(IllegalArgumentException::class.java) {
            UmpPartReader.readAll(byteArrayOf(0x80.toByte()))
        }
        assertThrows(IllegalArgumentException::class.java) {
            UmpPartReader.readAll(byteArrayOf(1, 3, 9))
        }
    }

    @Test
    fun enforcesPartAndCountLimits() {
        assertThrows(IllegalArgumentException::class.java) {
            UmpPartReader.readAll(frame(1, byteArrayOf(1, 2)), maxPartBytes = 1)
        }
        assertThrows(IllegalArgumentException::class.java) {
            UmpPartReader.readAll(frame(1, byteArrayOf()) + frame(2, byteArrayOf()), maxParts = 1)
        }
    }

    @Test
    fun rejectsNegativeValuesWhenEncoding() {
        assertThrows(IllegalArgumentException::class.java) {
            UmpPartReader.encodeInteger(-1)
        }
    }

    private fun frame(type: Int, payload: ByteArray): ByteArray =
        UmpPartReader.encodeInteger(type) +
            UmpPartReader.encodeInteger(payload.size) + payload
}
