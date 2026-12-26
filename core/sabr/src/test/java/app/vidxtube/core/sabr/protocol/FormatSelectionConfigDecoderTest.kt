package app.vidxtube.core.sabr.protocol

import app.vidxtube.core.network.UmpPart
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class FormatSelectionConfigDecoderTest {
    @Test fun decodesUnpackedAndPackedItagsAndOptionalMetadata() {
        val payload = byteArrayOf(
            0x10, 0x64,
            0x12, 0x02, 0x8c.toByte(), 0x01,
            0x1a, 0x03, 0x76, 0x69, 0x64,
            0x20, 0x80.toByte(), 0x10
        )
        val decoded = FormatSelectionConfigDecoder.decode(payload)
        assertEquals(listOf(100, 140), decoded.itags)
        assertEquals("vid", decoded.videoId)
        assertEquals(2048, decoded.resolution)
    }

    @Test fun preservesUnsetFieldsAndSkipsUnknownFields() {
        val decoded = FormatSelectionConfigDecoder.decode(byteArrayOf(0x08, 0x01))
        assertTrue(decoded.itags.isEmpty())
        assertEquals(null, decoded.videoId)
        assertEquals(null, decoded.resolution)
    }

    @Test fun rejectsMalformedPackedDataAndOversizedPayload() {
        assertThrows(IllegalArgumentException::class.java) {
            FormatSelectionConfigDecoder.decode(byteArrayOf(0x12, 0x02, 0x80.toByte(), 0x80.toByte()))
        }
        assertThrows(IllegalArgumentException::class.java) {
            FormatSelectionConfigDecoder.decode(ByteArray(10), maxPayloadBytes = 9)
        }
    }

    @Test fun dispatchesFormatSelectionConfig() {
        val decoded = UmpProtocolDecoder.decode(UmpPart(37, byteArrayOf(0x20, 0x80.toByte(), 0x10)))
        assertTrue(decoded is DecodedFormatSelectionConfig)
        assertEquals(2048, (decoded as DecodedFormatSelectionConfig).metadata.resolution)
    }
}
