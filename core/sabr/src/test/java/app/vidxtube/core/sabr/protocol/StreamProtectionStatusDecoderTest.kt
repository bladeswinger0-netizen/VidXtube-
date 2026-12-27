package app.vidxtube.core.sabr.protocol

import app.vidxtube.core.network.UmpPart
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamProtectionStatusDecoderTest {
    @Test fun decodesStatusAndRetryCount() {
        val decoded = StreamProtectionStatusDecoder.decode(byteArrayOf(0x08, 0x02, 0x10, 0x03))
        assertEquals(2, decoded.status)
        assertEquals(3, decoded.maxRetries)
    }

    @Test fun allowsMissingFieldsAndSkipsUnknownFields() {
        val decoded = StreamProtectionStatusDecoder.decode(byteArrayOf(0x18, 0x01))
        assertNull(decoded.status)
        assertNull(decoded.maxRetries)
    }

    @Test fun rejectsWrongWireTypeTruncationAndOversizedInput() {
        assertThrows(IllegalArgumentException::class.java) {
            StreamProtectionStatusDecoder.decode(byteArrayOf(0x0a, 0x00))
        }
        assertThrows(IllegalArgumentException::class.java) {
            StreamProtectionStatusDecoder.decode(byteArrayOf(0x08))
        }
        assertThrows(IllegalArgumentException::class.java) {
            StreamProtectionStatusDecoder.decode(ByteArray(8), maxPayloadBytes = 7)
        }
    }

    @Test fun dispatchesProtectionStatus() {
        val decoded = UmpProtocolDecoder.decode(UmpPart(58, byteArrayOf(0x08, 0x04)))
        assertTrue(decoded is DecodedStreamProtectionStatus)
        assertEquals(4, (decoded as DecodedStreamProtectionStatus).metadata.status)
    }
}
