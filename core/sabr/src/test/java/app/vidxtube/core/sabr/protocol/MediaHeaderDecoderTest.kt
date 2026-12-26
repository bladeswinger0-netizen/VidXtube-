package app.vidxtube.core.sabr.protocol

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaHeaderDecoderTest {
    @Test fun decodesKnownMediaHeaderFields() {
        val payload = byteArrayOf(
            0x08, 0x07,
            0x12, 0x03, 97, 98, 99,
            0x18, 0x25,
            0x20, 0x96.toByte(), 0x01,
            0x2a, 0x02, 120, 121,
            0x30, 0x64,
            0x38, 0x02,
            0x40, 0x01,
            0x48, 0x03,
            0x50, 0x80.toByte(), 0x20,
            0x58, 0x0a,
            0x60, 0x14,
            0x6a, 0x02, 0x08, 0x04,
            0x70, 0x40,
            0x7a, 0x02, 0x08, 0x01,
            0x80.toByte(), 0x01, 0x09,
            0x88.toByte(), 0x01, 0x0b,
            0x90.toByte(), 0x01, 0x0c
        )
        val decoded = MediaHeaderDecoder.decode(payload)
        assertEquals(7, decoded.headerId)
        assertEquals("abc", decoded.videoId)
        assertEquals(37, decoded.itag)
        assertEquals(150L, decoded.lmt)
        assertEquals("xy", decoded.xtags)
        assertEquals(100L, decoded.segmentByteRangeStart)
        assertEquals(2, decoded.compressionType)
        assertEquals(true, decoded.isInitializationSegment)
        assertEquals(3, decoded.segmentNum)
        assertEquals(4096L, decoded.bitrateBps)
        assertEquals(10L, decoded.startMs)
        assertEquals(20L, decoded.durationMs)
        assertEquals(4, decoded.formatId?.itag)
        assertEquals(64L, decoded.segmentLengthBytes)
        assertArrayEquals(byteArrayOf(0x08, 0x01), decoded.timeRangePayload)
        assertEquals(1L, decoded.timeRange?.startTicks)
        assertEquals(null, decoded.timeRange?.durationTicks)
        assertEquals(null, decoded.timeRange?.timescale)
        assertEquals(9L, decoded.segmentLmt)
        assertEquals(11L, decoded.offsetFromStartOfSegment)
        assertEquals(12L, decoded.partialBytesToReturn)
    }

    @Test fun skipsUnknownFieldsAndUsesLastDuplicateValue() {
        val payload = byteArrayOf(
            0x08, 0x01,
            0x98.toByte(), 0x06, 0x7b,
            0xa2.toByte(), 0x06, 0x02, 0x01, 0x02,
            0x08, 0x02
        )
        assertEquals(2, MediaHeaderDecoder.decode(payload).headerId)
    }

    @Test fun rejectsTruncatedMalformedAndOversizedInput() {
        assertThrows(IllegalArgumentException::class.java) { MediaHeaderDecoder.decode(byteArrayOf(0x08)) }
        assertThrows(IllegalArgumentException::class.java) { MediaHeaderDecoder.decode(byteArrayOf(0x12, 0x04, 0x61)) }
        assertThrows(IllegalArgumentException::class.java) { MediaHeaderDecoder.decode(byteArrayOf(0x0b)) }
        assertThrows(IllegalArgumentException::class.java) { MediaHeaderDecoder.decode(byteArrayOf(0x08, 0x01), 1) }
        assertThrows(IllegalArgumentException::class.java) { MediaHeaderDecoder.decode(byteArrayOf(0x0a, 0x00)) }
    }

    @Test fun rejectsInvalidUtf8() {
        assertThrows(java.nio.charset.CharacterCodingException::class.java) {
            MediaHeaderDecoder.decode(byteArrayOf(0x12, 0x01, 0xff.toByte()))
        }
    }

    @Test fun mapsKnownAndUnknownPartIds() {
        assertEquals(UmpPartType.MEDIA_HEADER, UmpPartType.fromId(20))
        assertEquals(UmpPartType.MEDIA, UmpPartType.fromId(21))
        assertEquals(UmpPartType.MEDIA_END, UmpPartType.fromId(22))
        assertEquals(UmpPartType.SABR_CONTEXT_UPDATE, UmpPartType.fromId(57))
        assertTrue(UmpPartType.fromId(999) == null)
    }
}
