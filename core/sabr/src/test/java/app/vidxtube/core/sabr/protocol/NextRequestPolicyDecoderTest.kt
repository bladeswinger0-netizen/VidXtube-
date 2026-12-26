package app.vidxtube.core.sabr.protocol

import app.vidxtube.core.network.UmpPart
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class NextRequestPolicyDecoderTest {
    @Test fun decodesAllKnownFields() {
        val payload = byteArrayOf(
            0x08, 0x64, 0x10, 0x78, 0x18, 0x0a, 0x20, 0x05,
            0x28, 0x14, 0x30, 0x1e, 0x3a, 0x03, 0x01, 0x02, 0x03,
            0x42, 0x03, 0x61, 0x62, 0x63, 0x48, 0x01
        )
        val decoded = NextRequestPolicyDecoder.decode(payload)
        assertEquals(100, decoded.targetAudioReadaheadMs)
        assertEquals(120, decoded.targetVideoReadaheadMs)
        assertEquals(10, decoded.maxTimeSinceLastRequestMs)
        assertEquals(5, decoded.backoffTimeMs)
        assertEquals(20, decoded.minAudioReadaheadMs)
        assertEquals(30, decoded.minVideoReadaheadMs)
        assertArrayEquals(byteArrayOf(1, 2, 3), decoded.playbackCookie)
        assertEquals("abc", decoded.videoId)
        assertTrue(decoded.sendInitialSabrRequest == true)
    }

    @Test fun preservesOptionalUnsetFieldsAndFalseBoolean() {
        val decoded = NextRequestPolicyDecoder.decode(byteArrayOf(0x48, 0x00))
        assertEquals(null, decoded.targetAudioReadaheadMs)
        assertEquals(false, decoded.sendInitialSabrRequest)
    }

    @Test fun skipsUnknownFieldsAndUsesLastDuplicateValue() {
        val decoded = NextRequestPolicyDecoder.decode(byteArrayOf(0x08, 0x01, 0x08, 0x03, 0x50, 0x09))
        assertEquals(3, decoded.targetAudioReadaheadMs)
    }

    @Test fun rejectsMalformedTruncatedAndOutOfRangeValues() {
        assertThrows(IllegalArgumentException::class.java) {
            NextRequestPolicyDecoder.decode(byteArrayOf(0x08))
        }
        assertThrows(IllegalArgumentException::class.java) {
            NextRequestPolicyDecoder.decode(byteArrayOf(0x48, 0x02))
        }
        assertThrows(IllegalArgumentException::class.java) {
            NextRequestPolicyDecoder.decode(byteArrayOf(0x08, 0xff.toByte(), 0xff.toByte(), 0xff.toByte(), 0xff.toByte(), 0x0f))
        }
        assertThrows(IllegalArgumentException::class.java) {
            NextRequestPolicyDecoder.decode(byteArrayOf(0x42, 0x02, 0x61), maxPayloadBytes = 2)
        }
    }

    @Test fun rejectsOversizedCookieAndInvalidVideoIdUtf8() {
        assertThrows(IllegalArgumentException::class.java) {
            NextRequestPolicyDecoder.decode(byteArrayOf(0x3a, 0x03, 1, 2, 3), maxPayloadBytes = 4)
        }
        assertThrows(Exception::class.java) {
            NextRequestPolicyDecoder.decode(byteArrayOf(0x42, 0x01, 0xff.toByte()))
        }
    }


    @Test fun rejectsCookieAboveItsDedicatedFieldLimit() {
        val length = 65_537
        val payload = ByteArray(4 + length)
        payload[0] = 0x3a
        payload[1] = 0x81.toByte()
        payload[2] = 0x80.toByte()
        payload[3] = 0x04
        assertThrows(IllegalArgumentException::class.java) {
            NextRequestPolicyDecoder.decode(payload)
        }
    }

    @Test fun dispatcherReturnsTypedNextRequestPolicy() {
        val decoded = UmpProtocolDecoder.decode(UmpPart(35, byteArrayOf(0x08, 0x2a)))
        assertTrue(decoded is DecodedNextRequestPolicy)
        assertEquals(42, (decoded as DecodedNextRequestPolicy).metadata.targetAudioReadaheadMs)
    }
}
