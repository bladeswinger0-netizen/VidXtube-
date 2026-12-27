package app.vidxtube.core.sabr.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class TimeRangeDecoderTest {
    @Test fun decodesAllKnownFields() {
        val decoded = TimeRangeDecoder.decode(
            byteArrayOf(0x08, 0x96.toByte(), 0x01, 0x10, 0x20, 0x18, 0xe8.toByte(), 0x07)
        )
        assertEquals(150L, decoded.startTicks)
        assertEquals(32L, decoded.durationTicks)
        assertEquals(1000, decoded.timescale)
    }

    @Test fun skipsUnknownFieldsAndUsesLastDuplicate() {
        val decoded = TimeRangeDecoder.decode(
            byteArrayOf(0x08, 0x01, 0x20, 0x7f, 0x08, 0x02)
        )
        assertEquals(2L, decoded.startTicks)
    }

    @Test fun rejectsTruncatedMalformedAndOversizedPayloads() {
        assertThrows(IllegalArgumentException::class.java) {
            TimeRangeDecoder.decode(byteArrayOf(0x08))
        }
        assertThrows(IllegalArgumentException::class.java) {
            TimeRangeDecoder.decode(byteArrayOf(0x0b))
        }
        assertThrows(IllegalArgumentException::class.java) {
            TimeRangeDecoder.decode(byteArrayOf(0x08, 0x01), 1)
        }
        assertThrows(IllegalArgumentException::class.java) {
            TimeRangeDecoder.decode(byteArrayOf(0x18, 0x80.toByte(), 0x80.toByte(), 0x80.toByte(), 0x80.toByte(), 0x08))
        }
    }
}
