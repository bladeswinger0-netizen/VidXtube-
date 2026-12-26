package app.vidxtube.core.sabr.protocol

import app.vidxtube.core.network.UmpPart
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackStartPolicyDecoderTest {
    @Test fun decodesNestedPoliciesAndTimeouts() {
        val payload = byteArrayOf(
            0x0a, 0x06, 0x08, 0x88.toByte(), 0x27, 0x10, 0xb0.toByte(), 0x09,
            0x12, 0x03, 0x10, 0xbc.toByte(), 0x05,
            0x1a, 0x03, 0x76, 0x69, 0x64,
            0x20, 0x64, 0x28, 0xc8.toByte(), 0x01
        )
        val decoded = PlaybackStartPolicyDecoder.decode(payload)
        assertEquals(5000, decoded.startMinReadaheadPolicy?.minBandwidthBytesPerSec)
        assertEquals(1200, decoded.startMinReadaheadPolicy?.minReadaheadMs)
        assertEquals(700, decoded.resumeMinReadaheadPolicy?.minReadaheadMs)
        assertEquals("vid", decoded.videoId)
        assertEquals(100, decoded.startTimeoutMs)
        assertEquals(200, decoded.resumeTimeoutMs)
    }

    @Test fun skipsUnknownFieldsAndPreservesUnsetOptionals() {
        val decoded = PlaybackStartPolicyDecoder.decode(byteArrayOf(0x30, 0x01))
        assertEquals(null, decoded.videoId)
        assertEquals(null, decoded.startTimeoutMs)
    }

    @Test fun rejectsMalformedNestedAndOutOfRangeValues() {
        assertThrows(IllegalArgumentException::class.java) {
            PlaybackStartPolicyDecoder.decode(byteArrayOf(0x0a, 0x02, 0x08))
        }
        assertThrows(IllegalArgumentException::class.java) {
            PlaybackStartPolicyDecoder.decode(byteArrayOf(0x20, 0xff.toByte(), 0xff.toByte(), 0xff.toByte(), 0xff.toByte(), 0x0f))
        }
        assertThrows(Exception::class.java) {
            PlaybackStartPolicyDecoder.decode(byteArrayOf(0x1a, 0x01, 0xff.toByte()))
        }
    }

    @Test fun dispatcherReturnsTypedPlaybackStartPolicy() {
        val decoded = UmpProtocolDecoder.decode(UmpPart(47, byteArrayOf(0x20, 0x2a)))
        assertTrue(decoded is DecodedPlaybackStartPolicy)
        assertEquals(42, (decoded as DecodedPlaybackStartPolicy).metadata.startTimeoutMs)
    }
}
