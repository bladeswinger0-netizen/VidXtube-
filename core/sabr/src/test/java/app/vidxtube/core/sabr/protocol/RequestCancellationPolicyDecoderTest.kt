package app.vidxtube.core.sabr.protocol

import app.vidxtube.core.network.UmpPart
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class RequestCancellationPolicyDecoderTest {
    @Test fun decodesPolicyAndRepeatedItems() {
        val payload = byteArrayOf(
            0x08, 0x64,
            0x12, 0x06, 0x08, 0x07, 0x10, 0x08, 0x18, 0x09,
            0x12, 0x02, 0x18, 0x0a,
            0x18, 0x32
        )
        val decoded = RequestCancellationPolicyDecoder.decode(payload)
        assertEquals(100, decoded.policyEnforcementIntervalMs)
        assertEquals(2, decoded.items.size)
        assertEquals(7, decoded.items[0].unknownField1)
        assertEquals(8, decoded.items[0].unknownField2)
        assertEquals(9, decoded.items[0].minReadaheadMs)
        assertEquals(10, decoded.items[1].minReadaheadMs)
        assertEquals(50, decoded.noDataTimeoutMs)
    }

    @Test fun preservesUnsetOptionalFieldsAndSkipsUnknownFields() {
        val decoded = RequestCancellationPolicyDecoder.decode(byteArrayOf(0x20, 0x01))
        assertEquals(null, decoded.policyEnforcementIntervalMs)
        assertTrue(decoded.items.isEmpty())
        assertEquals(null, decoded.noDataTimeoutMs)
    }

    @Test fun usesLastValueForDuplicateScalarFields() {
        val decoded = RequestCancellationPolicyDecoder.decode(
            byteArrayOf(0x08, 0x01, 0x08, 0x03, 0x18, 0x04, 0x18, 0x05)
        )
        assertEquals(3, decoded.policyEnforcementIntervalMs)
        assertEquals(5, decoded.noDataTimeoutMs)
    }

    @Test fun rejectsWrongWireTypesMalformedAndTruncatedValues() {
        assertThrows(IllegalArgumentException::class.java) {
            RequestCancellationPolicyDecoder.decode(byteArrayOf(0x08))
        }
        assertThrows(IllegalArgumentException::class.java) {
            RequestCancellationPolicyDecoder.decode(byteArrayOf(0x12, 0x04, 0x08, 0x01))
        }
        assertThrows(IllegalArgumentException::class.java) {
            RequestCancellationPolicyDecoder.decode(byteArrayOf(0x08, 0xff.toByte(), 0xff.toByte(), 0xff.toByte(), 0xff.toByte(), 0x0f))
        }
        assertThrows(IllegalArgumentException::class.java) {
            RequestCancellationPolicyDecoder.decode(byteArrayOf(0x08, 0x01), maxPayloadBytes = 1)
        }
    }

    @Test fun rejectsNegativeTimingValuesAndOversizedItem() {
        assertThrows(IllegalArgumentException::class.java) {
            RequestCancellationPolicyDecoder.decode(
                byteArrayOf(0x08, 0xff.toByte(), 0xff.toByte(), 0xff.toByte(), 0xff.toByte(), 0x0f)
            )
        }
        val oversizedItem = ByteArray(16 * 1024 + 1)
        val payload = byteArrayOf(0x12, 0x80.toByte(), 0x80.toByte(), 0x01) + oversizedItem
        assertThrows(IllegalArgumentException::class.java) {
            RequestCancellationPolicyDecoder.decode(payload)
        }
    }

    @Test fun dispatcherReturnsTypedCancellationPolicy() {
        val decoded = UmpProtocolDecoder.decode(UmpPart(53, byteArrayOf(0x08, 0x2a)))
        assertTrue(decoded is DecodedRequestCancellationPolicy)
        assertEquals(42, (decoded as DecodedRequestCancellationPolicy).metadata.policyEnforcementIntervalMs)
    }
}
