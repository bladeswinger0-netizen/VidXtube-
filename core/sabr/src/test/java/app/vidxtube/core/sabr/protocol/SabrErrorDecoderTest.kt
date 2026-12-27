package app.vidxtube.core.sabr.protocol

import app.vidxtube.core.network.UmpPart
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SabrErrorDecoderTest {
    @Test fun decodesTypeAndCode() {
        val decoded = SabrErrorDecoder.decode(byteArrayOf(0x0a, 0x06, 0x42, 0x41, 0x44, 0x5f, 0x52, 0x45, 0x10, 0x2a))
        assertEquals("BAD_RE", decoded.type)
        assertEquals(42, decoded.code)
    }

    @Test fun decodesSignedInt32AndAllowsUnknownFields() {
        val negativeOne = byteArrayOf(
            0x10, 0xff.toByte(), 0xff.toByte(), 0xff.toByte(), 0xff.toByte(),
            0xff.toByte(), 0xff.toByte(), 0xff.toByte(), 0xff.toByte(), 0xff.toByte(), 0x01,
            0x18, 0x07
        )
        val decoded = SabrErrorDecoder.decode(negativeOne)
        assertNull(decoded.type)
        assertEquals(-1, decoded.code)
    }

    @Test fun rejectsTruncatedInvalidUtf8AndOversizedPayloads() {
        assertThrows(IllegalArgumentException::class.java) {
            SabrErrorDecoder.decode(byteArrayOf(0x0a, 0x02, 0x41))
        }
        assertThrows(Exception::class.java) {
            SabrErrorDecoder.decode(byteArrayOf(0x0a, 0x01, 0xff.toByte()))
        }
        assertThrows(IllegalArgumentException::class.java) {
            SabrErrorDecoder.decode(byteArrayOf(0x0a, 0x01, 0x41), maxPayloadBytes = 2)
        }
        assertThrows(IllegalArgumentException::class.java) {
            SabrErrorDecoder.decode(byteArrayOf(0x08, 0x80.toByte()))
        }
    }

    @Test fun dispatcherReturnsTypedErrorMetadata() {
        val decoded = UmpProtocolDecoder.decode(UmpPart(44, byteArrayOf(0x0a, 0x01, 0x45, 0x10, 0x03)))
        assertTrue(decoded is DecodedSabrError)
        assertEquals("E", (decoded as DecodedSabrError).metadata.type)
        assertEquals(3, decoded.metadata.code)
    }
}
