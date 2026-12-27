package app.vidxtube.core.sabr.protocol

import app.vidxtube.core.network.UmpPart
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SnackbarMessageDecoderTest {
    @Test fun decodesOptionalIdAndDispatches() {
        assertEquals(42, SnackbarMessageDecoder.decode(byteArrayOf(0x08, 0x2a)).id)
        val decoded = UmpProtocolDecoder.decode(UmpPart(67, byteArrayOf(0x08, 0x07)))
        assertTrue(decoded is DecodedSnackbarMessage)
        assertEquals(7, (decoded as DecodedSnackbarMessage).metadata.id)
    }

    @Test fun allowsEmptyAndUnknownFields() {
        assertNull(SnackbarMessageDecoder.decode(byteArrayOf()).id)
        assertEquals(7, SnackbarMessageDecoder.decode(byteArrayOf(0x10, 0x01, 0x08, 0x07)).id)
    }

    @Test fun rejectsZeroAndFieldZeroTags() {
        assertThrows(IllegalArgumentException::class.java) {
            SnackbarMessageDecoder.decode(byteArrayOf(0x00))
        }
        assertThrows(IllegalArgumentException::class.java) {
            SnackbarMessageDecoder.decode(byteArrayOf(0x01))
        }
    }

    @Test fun rejectsWrongWireTruncatedAndOversizedPayloads() {
        assertThrows(IllegalArgumentException::class.java) {
            SnackbarMessageDecoder.decode(byteArrayOf(0x0a, 0x00))
        }
        assertThrows(IllegalArgumentException::class.java) {
            SnackbarMessageDecoder.decode(byteArrayOf(0x08, 0x80.toByte()))
        }
        assertThrows(IllegalArgumentException::class.java) {
            SnackbarMessageDecoder.decode(byteArrayOf(0x08, 0x01), maxPayloadBytes = 1)
        }
    }
}
