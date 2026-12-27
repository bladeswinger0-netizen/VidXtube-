package app.vidxtube.core.sabr.protocol

import app.vidxtube.core.network.UmpPart
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SabrContextUpdateDecoderTest {
    @Test fun decodesAllKnownFieldsAndCopiesOpaqueValue() {
        val payload = byteArrayOf(0x08, 0x07, 0x10, 0x02, 0x1a, 0x03, 1, 2, 3, 0x20, 0x01, 0x28, 0x02)
        val decoded = SabrContextUpdateDecoder.decode(payload)
        assertEquals(7, decoded.type)
        assertEquals(2, decoded.scope)
        assertArrayEquals(byteArrayOf(1, 2, 3), decoded.value)
        assertTrue(decoded.sendByDefault == true)
        assertEquals(2, decoded.writePolicy)
        decoded.value!![0] = 9
        assertFalse(payload[5].toInt() == 9)
    }

    @Test fun skipsUnknownFieldsAndUsesLastDuplicateValue() {
        val decoded = SabrContextUpdateDecoder.decode(byteArrayOf(0x08, 0x01, 0x08, 0x03, 0x30, 0x09))
        assertEquals(3, decoded.type)
    }

    @Test fun rejectsMalformedAndOversizedPayloads() {
        assertThrows(IllegalArgumentException::class.java) { SabrContextUpdateDecoder.decode(byteArrayOf(0x08)) }
        assertThrows(IllegalArgumentException::class.java) {
            SabrContextUpdateDecoder.decode(byteArrayOf(0x20, 0x02))
        }
        assertThrows(IllegalArgumentException::class.java) {
            SabrContextUpdateDecoder.decode(byteArrayOf(0x1a, 0x03, 0x01), maxPayloadBytes = 2)
        }
    }

    @Test fun dispatchesContextUpdateAsTypedMetadata() {
        val decoded = UmpProtocolDecoder.decode(UmpPart(57, byteArrayOf(0x08, 0x05)))
        assertTrue(decoded is DecodedSabrContextUpdate)
        assertEquals(5, (decoded as DecodedSabrContextUpdate).metadata.type)
    }
}
