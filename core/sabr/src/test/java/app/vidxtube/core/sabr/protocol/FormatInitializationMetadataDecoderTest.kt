package app.vidxtube.core.sabr.protocol

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class FormatInitializationMetadataDecoderTest {
    @Test fun decodesMetadataAndNestedFormatIdAndRanges() {
        val payload = byteArrayOf(
            0x0a, 0x03, 97, 98, 99,
            0x12, 0x09, 0x08, 0x95.toByte(), 0x01, 0x10, 0x96.toByte(), 0x01, 0x1a, 0x01, 120,
            0x18, 0x64,
            0x20, 0x02,
            0x2a, 0x09, 0x76, 0x69, 0x64, 0x65, 0x6f, 0x2f, 0x6d, 0x70, 0x34,
            0x32, 0x04, 0x18, 0x0a, 0x20, 0x14,
            0x3a, 0x04, 0x18, 0x01, 0x20, 0x02,
            0x40, 0x03,
            0x48, 0x04,
            0x50, 0x05,
            0x5a, 0x02, 0x69, 0x64,
            0x62, 0x03, 1, 2, 3
        )
        val decoded = FormatInitializationMetadataDecoder.decode(payload)
        assertEquals("abc", decoded.videoId)
        assertEquals(149, decoded.formatId?.itag)
        assertEquals(150L, decoded.formatId?.lastModified)
        assertEquals("x", decoded.formatId?.xtags)
        assertEquals(100L, decoded.endTimeMs)
        assertEquals(2L, decoded.endSegmentNum)
        assertEquals("video/mp4", decoded.mimeType)
        assertEquals(10, decoded.initSegmentRange?.start)
        assertEquals(20, decoded.initSegmentRange?.end)
        assertEquals(1, decoded.indexRange?.start)
        assertEquals(2, decoded.indexRange?.end)
        assertEquals(3L, decoded.field8)
        assertEquals(4L, decoded.endTimeTicks)
        assertEquals(5L, decoded.endTimeTimescale)
        assertEquals("id", decoded.clipId)
        assertArrayEquals(byteArrayOf(1, 2, 3), decoded.formatStream)
    }

    @Test fun skipsUnknownFieldsAndUsesLastDuplicate() {
        val payload = byteArrayOf(0x0a, 0x01, 0x61, 0x98.toByte(), 0x06, 0x7b, 0x0a, 0x01, 0x62)
        assertEquals("b", FormatInitializationMetadataDecoder.decode(payload).videoId)
    }

    @Test fun rejectsTruncatedMalformedAndOversizedInput() {
        assertThrows(IllegalArgumentException::class.java) {
            FormatInitializationMetadataDecoder.decode(byteArrayOf(0x0a, 0x04, 0x61))
        }
        assertThrows(IllegalArgumentException::class.java) {
            FormatInitializationMetadataDecoder.decode(byteArrayOf(0x12, 0x02, 0x0a, 0x00))
        }
        assertThrows(IllegalArgumentException::class.java) {
            FormatInitializationMetadataDecoder.decode(byteArrayOf(0x0b))
        }
        assertThrows(IllegalArgumentException::class.java) {
            FormatInitializationMetadataDecoder.decode(byteArrayOf(0x0a, 0x00), 1)
        }
    }

    @Test fun rejectsInvalidUtf8() {
        assertThrows(java.nio.charset.CharacterCodingException::class.java) {
            FormatInitializationMetadataDecoder.decode(byteArrayOf(0x0a, 0x01, 0xff.toByte()))
        }
    }
}
