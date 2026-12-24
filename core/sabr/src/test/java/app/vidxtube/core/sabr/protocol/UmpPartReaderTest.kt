package app.vidxtube.core.sabr.protocol

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertNull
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

    @Test
    fun streamReaderReadsPartsAcrossShortReads() {
        val encoded = UmpPartReader.encodeInteger(3) +
            UmpPartReader.encodeInteger(4) + byteArrayOf(1, 2, 3, 4)
        val input = object : java.io.ByteArrayInputStream(encoded) {
            override fun read(b: ByteArray, off: Int, len: Int): Int =
                super.read(b, off, minOf(len, 2))
        }
        val parts = UmpPartReader.readAll(input)
        assertEquals(1, parts.size)
        assertEquals(3, parts.single().type)
        assertArrayEquals(byteArrayOf(1, 2, 3, 4), parts.single().payload)
    }

    @Test
    fun streamReaderReturnsNullOnlyAtCleanBoundary() {
        assertNull(UmpPartReader.readNext(java.io.ByteArrayInputStream(byteArrayOf())))
        val truncated = UmpPartReader.encodeInteger(2) + UmpPartReader.encodeInteger(3) + byteArrayOf(1)
        assertThrows(IllegalStateException::class.java) {
            UmpPartReader.readNext(java.io.ByteArrayInputStream(truncated))
        }
    }
}
