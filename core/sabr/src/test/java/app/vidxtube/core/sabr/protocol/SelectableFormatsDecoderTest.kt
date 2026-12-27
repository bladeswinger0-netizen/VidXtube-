package app.vidxtube.core.sabr.protocol

import app.vidxtube.core.network.UmpPart
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SelectableFormatsDecoderTest {
    @Test fun decodesVideoAudioIdsAndFormatCategories() {
        val payload = byteArrayOf(
            0x0a, 0x02, 0x08, 0x64,
            0x12, 0x02, 0x08, 0x65,
            0x1a, 0x03, 0x76, 0x69, 0x64,
            0x22, 0x04, 0x0a, 0x02, 0x08, 0x66,
            0x2a, 0x02, 0x0a, 0x00,
            0x32, 0x02, 0x0a, 0x00,
            0x3a, 0x02, 0x0a, 0x00
        )
        val decoded = SelectableFormatsDecoder.decode(payload)
        assertEquals(100, decoded.selectableVideoFormatIds.single().itag)
        assertEquals(101, decoded.selectableAudioFormatIds.single().itag)
        assertEquals("vid", decoded.videoId)
        assertEquals(102, decoded.selectableVideoFormats.single().formatId?.itag)
        assertEquals(1, decoded.selectableAudioFormats.size)
        assertEquals(1, decoded.selectableCaptionFormats.size)
        assertEquals(1, decoded.restrictedFormats.size)
    }

    @Test fun emptyPayloadProducesEmptyListsAndUnknownFieldsAreSkipped() {
        assertTrue(SelectableFormatsDecoder.decode(byteArrayOf()).selectableVideoFormats.isEmpty())
        // Field 15 is not defined by SelectableFormats; unknown fields must be skipped.
        assertTrue(SelectableFormatsDecoder.decode(byteArrayOf(0x78, 0x01)).selectableAudioFormatIds.isEmpty())
    }

    @Test fun rejectsMalformedNestedMessagesAndOversizedPayloads() {
        assertThrows(IllegalArgumentException::class.java) {
            SelectableFormatsDecoder.decode(byteArrayOf(0x0a, 0x02, 0x08))
        }
        assertThrows(IllegalArgumentException::class.java) {
            SelectableFormatsDecoder.decode(ByteArray(10), maxPayloadBytes = 9)
        }
    }

    @Test fun dispatchesSelectableFormats() {
        val decoded = UmpProtocolDecoder.decode(UmpPart(51, byteArrayOf(0x0a, 0x02, 0x08, 0x64)))
        assertTrue(decoded is DecodedSelectableFormats)
        assertEquals(100, (decoded as DecodedSelectableFormats).metadata.selectableVideoFormatIds.single().itag)
    }
}
