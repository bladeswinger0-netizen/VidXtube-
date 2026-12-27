package app.vidxtube.core.sabr.protocol

import app.vidxtube.core.network.UmpPart
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class UmpProtocolDecoderTest {
    @Test fun dispatchesMediaHeaderToTypedDecoder() {
        val decoded = UmpProtocolDecoder.decode(UmpPart(20, byteArrayOf(0x08, 0x07)))
        assertTrue(decoded is DecodedMediaHeader)
        assertEquals(7, (decoded as DecodedMediaHeader).metadata.headerId)
    }

    @Test fun dispatchesMediaEndToTypedDecoder() {
        val decoded = UmpProtocolDecoder.decode(UmpPart(22, byteArrayOf(0xff.toByte(), 1)))
        assertTrue(decoded is DecodedMediaEnd)
        assertEquals(255, (decoded as DecodedMediaEnd).metadata.headerId)
        assertArrayEquals(byteArrayOf(1), decoded.metadata.trailingPayload)
    }

    @Test fun dispatchesFormatInitializationMetadata() {
        val decoded = UmpProtocolDecoder.decode(UmpPart(42, byteArrayOf(0x0a, 0x01, 0x61)))
        assertTrue(decoded is DecodedFormatInitialization)
        assertEquals("a", (decoded as DecodedFormatInitialization).metadata.videoId)
    }

    @Test fun dispatchesPlaybackStartPolicyAndAllowedCachedFormats() {
        assertTrue(UmpProtocolDecoder.decode(UmpPart(47, byteArrayOf(0x20, 0x2a))) is DecodedPlaybackStartPolicy)
        assertTrue(UmpProtocolDecoder.decode(UmpPart(48, byteArrayOf())) is DecodedAllowedCachedFormats)
    }

    @Test fun dispatchesFormatSelectionAndSelectableFormats() {
        assertTrue(UmpProtocolDecoder.decode(UmpPart(37, byteArrayOf())) is DecodedFormatSelectionConfig)
        assertTrue(UmpProtocolDecoder.decode(UmpPart(51, byteArrayOf())) is DecodedSelectableFormats)
    }

    @Test fun dispatchesRequestAndContextPolicyMetadata() {
        assertTrue(UmpProtocolDecoder.decode(UmpPart(52, byteArrayOf())) is DecodedRequestIdentifier)
        assertTrue(UmpProtocolDecoder.decode(UmpPart(59, byteArrayOf())) is DecodedSabrContextSendingPolicy)
    }

    @Test fun dispatchesStreamProtectionStatusMetadata() {
        val decoded = UmpProtocolDecoder.decode(UmpPart(58, byteArrayOf(0x08, 0x01)))
        assertTrue(decoded is DecodedStreamProtectionStatus)
        assertEquals(1, (decoded as DecodedStreamProtectionStatus).metadata.status)
    }

    @Test fun leavesMediaAndUnknownPartsOpaqueAndCopiesPayload() {
        val original = byteArrayOf(4, 5, 6)
        val media = UmpProtocolDecoder.decode(UmpPart(21, original)) as OpaqueUmpPart
        val unknown = UmpProtocolDecoder.decode(UmpPart(999, original)) as OpaqueUmpPart
        original[0] = 0
        assertEquals(21, media.typeId)
        assertEquals(999, unknown.typeId)
        assertArrayEquals(byteArrayOf(4, 5, 6), media.payload)
        assertArrayEquals(byteArrayOf(4, 5, 6), unknown.payload)
    }

    @Test fun rejectsMalformedKnownMetadataInsteadOfSilentlyDowngrading() {
        assertThrows(IllegalArgumentException::class.java) {
            UmpProtocolDecoder.decode(UmpPart(20, byteArrayOf(0x08)))
        }
        assertThrows(IllegalArgumentException::class.java) {
            UmpProtocolDecoder.decode(UmpPart(22, byteArrayOf()))
        }
    }
}
