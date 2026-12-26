package app.vidxtube.core.sabr.protocol

import app.vidxtube.core.network.UmpPart
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SabrSeekDecoderTest {
    @Test fun decodesSeekTimeTimescaleAndNumericSource() {
        val decoded = SabrSeekDecoder.decode(byteArrayOf(0x08, 0x7b, 0x10, 0xe8.toByte(), 0x07, 0x18, 0x02))
        assertEquals(123L, decoded.seekMediaTime)
        assertEquals(1000, decoded.seekMediaTimescale)
        assertEquals(2, decoded.seekSource)
    }

    @Test fun allowsEmptyAndUnknownFields() {
        assertNull(SabrSeekDecoder.decode(byteArrayOf()).seekMediaTime)
        val decoded = SabrSeekDecoder.decode(byteArrayOf(0x20, 0x01, 0x08, 0x05))
        assertEquals(5L, decoded.seekMediaTime)
    }

    @Test fun rejectsWrongWireTruncatedAndOversizedPayloads() {
        assertThrows(IllegalArgumentException::class.java) {
            SabrSeekDecoder.decode(byteArrayOf(0x0a, 0x00))
        }
        assertThrows(IllegalArgumentException::class.java) {
            SabrSeekDecoder.decode(byteArrayOf(0x08, 0x80.toByte()))
        }
        assertThrows(IllegalArgumentException::class.java) {
            SabrSeekDecoder.decode(byteArrayOf(0x08, 0x01), maxPayloadBytes = 1)
        }
    }

    @Test fun dispatcherReturnsTypedSeekMetadata() {
        val decoded = UmpProtocolDecoder.decode(UmpPart(45, byteArrayOf(0x08, 0x2a)))
        assertTrue(decoded is DecodedSabrSeek)
        assertEquals(42L, (decoded as DecodedSabrSeek).metadata.seekMediaTime)
    }
}
