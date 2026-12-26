package app.vidxtube.core.sabr.protocol

import app.vidxtube.core.network.UmpPart
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class AllowedCachedFormatsDecoderTest {
    @Test fun decodesRepeatedNestedFormatIds() {
        val payload = byteArrayOf(
            0x0a, 0x02, 0x08, 0x64,
            0x0a, 0x03, 0x08, 0x8c.toByte(), 0x01
        )
        val decoded = AllowedCachedFormatsDecoder.decode(payload)
        assertEquals(2, decoded.formats.size)
        assertEquals(100, decoded.formats[0].itag)
        assertEquals(140, decoded.formats[1].itag)
        assertEquals(null, decoded.formats[1].xtags)
    }

    @Test fun returnsEmptyListForEmptyPayloadAndSkipsUnknownFields() {
        assertTrue(AllowedCachedFormatsDecoder.decode(byteArrayOf()).formats.isEmpty())
        assertTrue(AllowedCachedFormatsDecoder.decode(byteArrayOf(0x10, 0x01)).formats.isEmpty())
    }

    @Test fun rejectsMalformedNestedAndOversizedPayloads() {
        assertThrows(IllegalArgumentException::class.java) {
            AllowedCachedFormatsDecoder.decode(byteArrayOf(0x0a, 0x02, 0x08))
        }
        assertThrows(IllegalArgumentException::class.java) {
            AllowedCachedFormatsDecoder.decode(ByteArray(10), maxPayloadBytes = 9)
        }
    }

    @Test fun dispatcherReturnsTypedAllowedCachedFormats() {
        val decoded = UmpProtocolDecoder.decode(UmpPart(48, byteArrayOf(0x0a, 0x02, 0x08, 0x64)))
        assertTrue(decoded is DecodedAllowedCachedFormats)
        assertEquals(100, (decoded as DecodedAllowedCachedFormats).metadata.formats.single().itag)
    }
}
