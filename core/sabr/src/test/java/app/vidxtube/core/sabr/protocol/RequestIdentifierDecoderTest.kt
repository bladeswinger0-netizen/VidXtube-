package app.vidxtube.core.sabr.protocol

import app.vidxtube.core.network.UmpPart
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class RequestIdentifierDecoderTest {
    @Test fun decodesTokenAndMissingToken() {
        assertEquals("abc", RequestIdentifierDecoder.decode(byteArrayOf(0x0a, 0x03, 0x61, 0x62, 0x63)).token)
        assertNull(RequestIdentifierDecoder.decode(byteArrayOf()).token)
    }

    @Test fun skipsUnknownFieldsAndRejectsMalformedOrOversizedInput() {
        assertEquals("x", RequestIdentifierDecoder.decode(byteArrayOf(0x10, 0x01, 0x0a, 0x01, 0x78)).token)
        assertThrows(IllegalArgumentException::class.java) {
            RequestIdentifierDecoder.decode(byteArrayOf(0x0a, 0x02, 0x61))
        }
        assertThrows(Exception::class.java) {
            RequestIdentifierDecoder.decode(byteArrayOf(0x0a, 0x01, 0xff.toByte()))
        }
        assertThrows(IllegalArgumentException::class.java) {
            RequestIdentifierDecoder.decode(byteArrayOf(0x0a, 0x01, 0x78), maxPayloadBytes = 2)
        }
    }

    @Test fun dispatchesRequestIdentifier() {
        val decoded = UmpProtocolDecoder.decode(UmpPart(52, byteArrayOf(0x0a, 0x01, 0x74)))
        assertTrue(decoded is DecodedRequestIdentifier)
        assertEquals("t", (decoded as DecodedRequestIdentifier).metadata.token)
    }
}
