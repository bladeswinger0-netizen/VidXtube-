package app.vidxtube.core.sabr.protocol

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class MediaEndDecoderTest {
    @Test fun decodesUnsignedHeaderIdAndEmptyTail() {
        val decoded = MediaEndDecoder.decode(byteArrayOf(0xff.toByte()))
        assertEquals(255, decoded.headerId)
        assertArrayEquals(byteArrayOf(), decoded.trailingPayload)
    }

    @Test fun preservesTrailingBytes() {
        val decoded = MediaEndDecoder.decode(byteArrayOf(7, 1, 2, 3))
        assertEquals(7, decoded.headerId)
        assertArrayEquals(byteArrayOf(1, 2, 3), decoded.trailingPayload)
    }

    @Test fun rejectsEmptyAndOversizedPayloads() {
        assertThrows(IllegalArgumentException::class.java) { MediaEndDecoder.decode(byteArrayOf()) }
        assertThrows(IllegalArgumentException::class.java) { MediaEndDecoder.decode(byteArrayOf(1, 2), 1) }
    }
}
