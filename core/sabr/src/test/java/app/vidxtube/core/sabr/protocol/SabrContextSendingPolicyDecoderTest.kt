package app.vidxtube.core.sabr.protocol

import app.vidxtube.core.network.UmpPart
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SabrContextSendingPolicyDecoderTest {
    @Test fun decodesUnpackedAndPackedPolicyLists() {
        val payload = byteArrayOf(
            0x08, 0x01, 0x08, 0x02,
            0x12, 0x02, 0x03, 0x04,
            0x18, 0x05
        )
        val decoded = SabrContextSendingPolicyDecoder.decode(payload)
        assertEquals(listOf(1, 2), decoded.startPolicy)
        assertEquals(listOf(3, 4), decoded.stopPolicy)
        assertEquals(listOf(5), decoded.discardPolicy)
    }

    @Test fun emptyPayloadAndUnknownFieldsAreSafe() {
        val decoded = SabrContextSendingPolicyDecoder.decode(byteArrayOf(0x20, 0x01))
        assertTrue(decoded.startPolicy.isEmpty())
        assertTrue(decoded.stopPolicy.isEmpty())
        assertTrue(decoded.discardPolicy.isEmpty())
    }

    @Test fun rejectsMalformedAndOversizedInput() {
        assertThrows(IllegalArgumentException::class.java) {
            SabrContextSendingPolicyDecoder.decode(byteArrayOf(0x0a, 0x02, 0x01))
        }
        assertThrows(IllegalArgumentException::class.java) {
            SabrContextSendingPolicyDecoder.decode(ByteArray(8), maxPayloadBytes = 7)
        }
    }

    @Test fun dispatchesPolicyMetadata() {
        val decoded = UmpProtocolDecoder.decode(UmpPart(59, byteArrayOf(0x08, 0x07)))
        assertTrue(decoded is DecodedSabrContextSendingPolicy)
        assertEquals(listOf(7), (decoded as DecodedSabrContextSendingPolicy).metadata.startPolicy)
    }
}
