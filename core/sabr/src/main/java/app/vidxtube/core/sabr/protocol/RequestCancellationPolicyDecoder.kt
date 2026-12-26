package app.vidxtube.core.sabr.protocol

/**
 * Server-provided request cancellation thresholds. Item fields 1 and 2 are
 * intentionally retained under neutral names because upstream marks them unknown.
 * This metadata is not an instruction to cancel a live request.
 */
data class RequestCancellationPolicyItem(
    val unknownField1: Int? = null,
    val unknownField2: Int? = null,
    val minReadaheadMs: Int? = null
)

data class RequestCancellationPolicyMetadata(
    val policyEnforcementIntervalMs: Int? = null,
    val items: List<RequestCancellationPolicyItem> = emptyList(),
    val noDataTimeoutMs: Int? = null
)

/** Bounded decoder for video_streaming.RequestCancellationPolicy (UMP part 53). */
object RequestCancellationPolicyDecoder {
    const val DEFAULT_MAX_PAYLOAD_BYTES = 256 * 1024
    private const val MAX_ITEMS = 1_024
    private const val MAX_ITEM_BYTES = 16 * 1024

    fun decode(
        payload: ByteArray,
        maxPayloadBytes: Int = DEFAULT_MAX_PAYLOAD_BYTES
    ): RequestCancellationPolicyMetadata {
        require(maxPayloadBytes >= 0) { "maxPayloadBytes must not be negative" }
        require(payload.size <= maxPayloadBytes) { "RequestCancellationPolicy exceeds configured limit" }
        val reader = Reader(payload)
        var enforcementInterval: Int? = null
        val items = ArrayList<RequestCancellationPolicyItem>()
        var noDataTimeout: Int? = null

        while (!reader.exhausted()) {
            val tag = reader.varint()
            require(tag in 1..Int.MAX_VALUE.toLong()) { "Invalid RequestCancellationPolicy field tag" }
            val field = (tag ushr 3).toInt()
            val wire = (tag and 7).toInt()
            when (field) {
                1 -> {
                    reader.requireWire(wire, 0)
                    enforcementInterval = reader.nonNegativeInt32("policyEnforcementIntervalMs")
                }
                2 -> {
                    reader.requireWire(wire, 2)
                    require(items.size < MAX_ITEMS) { "RequestCancellationPolicy item count exceeds limit" }
                    val nested = reader.bytes(MAX_ITEM_BYTES, "item")
                    items += decodeItem(nested)
                }
                3 -> {
                    reader.requireWire(wire, 0)
                    noDataTimeout = reader.nonNegativeInt32("noDataTimeoutMs")
                }
                else -> reader.skip(wire)
            }
        }
        return RequestCancellationPolicyMetadata(enforcementInterval, items.toList(), noDataTimeout)
    }

    private fun decodeItem(payload: ByteArray): RequestCancellationPolicyItem {
        val reader = Reader(payload)
        var unknown1: Int? = null
        var unknown2: Int? = null
        var minReadahead: Int? = null
        while (!reader.exhausted()) {
            val tag = reader.varint()
            require(tag in 1..Int.MAX_VALUE.toLong()) { "Invalid cancellation policy item field tag" }
            val field = (tag ushr 3).toInt()
            val wire = (tag and 7).toInt()
            when (field) {
                1 -> { reader.requireWire(wire, 0); unknown1 = reader.int32() }
                2 -> { reader.requireWire(wire, 0); unknown2 = reader.int32() }
                3 -> {
                    reader.requireWire(wire, 0)
                    minReadahead = reader.nonNegativeInt32("minReadaheadMs")
                }
                else -> reader.skip(wire)
            }
        }
        return RequestCancellationPolicyItem(unknown1, unknown2, minReadahead)
    }

    private class Reader(private val bytes: ByteArray) {
        private var offset = 0
        fun exhausted() = offset == bytes.size

        fun varint(): Long {
            var result = 0L
            for (index in 0 until 10) {
                require(offset < bytes.size) { "Truncated protobuf varint" }
                val next = bytes[offset++].toInt() and 0xff
                if (index == 9) require(next <= 1) { "Protobuf varint exceeds 64 bits" }
                result = result or ((next and 0x7f).toLong() shl (index * 7))
                if ((next and 0x80) == 0) return result
            }
            throw IllegalArgumentException("Malformed protobuf varint")
        }

        fun int32(): Int {
            val raw = varint()
            require(raw >= 0 || raw < 0) { "Invalid int32 value" }
            return raw.toInt()
        }

        fun nonNegativeInt32(fieldName: String): Int {
            val raw = varint()
            require(raw in 0..Int.MAX_VALUE.toLong()) { "RequestCancellationPolicy $fieldName out of range" }
            return raw.toInt()
        }

        fun requireWire(actual: Int, expected: Int) {
            require(actual == expected) { "Unexpected protobuf wire type $actual; expected $expected" }
        }

        fun bytes(maxBytes: Int, fieldName: String): ByteArray {
            val size = varint()
            require(size in 0..maxBytes.toLong()) { "RequestCancellationPolicy $fieldName exceeds size limit" }
            require(size <= (bytes.size - offset).toLong()) { "Truncated RequestCancellationPolicy $fieldName" }
            val length = size.toInt()
            return bytes.copyOfRange(offset, offset + length).also { offset += length }
        }

        fun skip(wire: Int) {
            when (wire) {
                0 -> varint()
                1 -> advance(8)
                2 -> {
                    val size = varint()
                    require(size in 0..(bytes.size - offset).toLong()) { "Truncated protobuf length-delimited field" }
                    offset += size.toInt()
                }
                5 -> advance(4)
                else -> throw IllegalArgumentException("Unsupported protobuf wire type $wire")
            }
        }

        private fun advance(count: Int) {
            require(count <= bytes.size - offset) { "Truncated protobuf fixed-width field" }
            offset += count
        }
    }
}
