package app.vidxtube.core.sabr.protocol

import app.vidxtube.core.network.UmpPart
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SabrLiveMetadataDecoderTest {
    @Test fun decodesLiveIdentifiersClockAndSeekableWindow() {
        val payload = byteArrayOf(
            0x0a, 0x04, 0x6c, 0x69, 0x76, 0x65,
            0x18, 0x09, 0x20, 0x0a, 0x28, 0x0b,
            0x32, 0x03, 0x61, 0x62, 0x63,
            0x40, 0x01, 0x50, 0x0c, 0x60, 0x0d,
            0x68, 0xe8.toByte(), 0x07, 0x70, 0x0e,
            0x78, 0xe8.toByte(), 0x07
        )
        val decoded = SabrLiveMetadataDecoder.decode(payload)
        assertEquals("live", decoded.broadcastId)
        assertEquals(9L, decoded.headSequenceNumber)
        assertEquals(10L, decoded.headTimeMs)
        assertEquals(11L, decoded.wallTimeMs)
        assertEquals("abc", decoded.videoId)
        assertEquals(true, decoded.postLiveDvr)
        assertEquals(12L, decoded.headM)
        assertEquals(13L, decoded.minSeekableTimeTicks)
        assertEquals(1000, decoded.minSeekableTimescale)
        assertEquals(14L, decoded.maxSeekableTimeTicks)
        assertEquals(1000, decoded.maxSeekableTimescale)
    }

    @Test fun allowsMissingFieldsAndSkipsUnknownFields() {
        assertNull(SabrLiveMetadataDecoder.decode(byteArrayOf()).broadcastId)
        assertEquals("x", SabrLiveMetadataDecoder.decode(byteArrayOf(0x10, 0x01, 0x0a, 0x01, 0x78)).broadcastId)
    }

    @Test fun rejectsInvalidBooleanUtf8WrongWireTruncationAndOversize() {
        assertThrows(IllegalArgumentException::class.java) {
            SabrLiveMetadataDecoder.decode(byteArrayOf(0x40, 0x02))
        }
        assertThrows(Exception::class.java) {
            SabrLiveMetadataDecoder.decode(byteArrayOf(0x0a, 0x01, 0xff.toByte()))
        }
        assertThrows(IllegalArgumentException::class.java) {
            SabrLiveMetadataDecoder.decode(byteArrayOf(0x0a, 0x02, 0x61))
        }
        assertThrows(IllegalArgumentException::class.java) {
            SabrLiveMetadataDecoder.decode(byteArrayOf(0x0a, 0x01, 0x78), maxPayloadBytes = 2)
        }
    }

    @Test fun dispatcherReturnsTypedLiveMetadata() {
        val decoded = UmpProtocolDecoder.decode(UmpPart(31, byteArrayOf(0x0a, 0x01, 0x78)))
        assertTrue(decoded is DecodedLiveMetadata)
        assertEquals("x", (decoded as DecodedLiveMetadata).metadata.broadcastId)
    }
}
