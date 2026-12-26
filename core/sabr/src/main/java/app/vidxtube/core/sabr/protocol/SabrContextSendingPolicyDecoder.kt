package app.vidxtube.core.sabr.protocol

/** Numeric policy lists are preserved verbatim; no policy is applied by this decoder. */
data class SabrContextSendingPolicyMetadata(
    val startPolicy: List<Int>,
    val stopPolicy: List<Int>,
    val discardPolicy: List<Int>
)

/** Bounded decoder for video_streaming.SabrContextSendingPolicy (UMP part 59). */
object SabrContextSendingPolicyDecoder {
    const val DEFAULT_MAX_PAYLOAD_BYTES = 64 * 1024
    private const val MAX_ENTRIES_PER_LIST = 1024

    fun decode(
        payload: ByteArray,
        maxPayloadBytes: Int = DEFAULT_MAX_PAYLOAD_BYTES
    ): SabrContextSendingPolicyMetadata {
        require(maxPayloadBytes >= 0) { "maxPayloadBytes must not be negative" }
        require(payload.size <= maxPayloadBytes) { "SabrContextSendingPolicy exceeds configured limit" }
        val reader = Reader(payload)
        val start = ArrayList<Int>()
        val stop = ArrayList<Int>()
        val discard = ArrayList<Int>()
        while (!reader.exhausted()) {
            val tag = reader.varint()
            require(tag in 1..Int.MAX_VALUE.toLong()) { "Invalid SabrContextSendingPolicy field tag" }
            val field = (tag ushr 3).toInt()
            val wire = (tag and 7).toInt()
            val target = when (field) {
                1 -> start
                2 -> stop
                3 -> discard
                else -> null
            }
            if (target == null) {
                reader.skip(wire)
            } else when (wire) {
                0 -> addBounded(target, reader.varint().toInt())
                2 -> {
                    val packed = Reader(reader.bytes(MAX_ENTRIES_PER_LIST * 10))
                    while (!packed.exhausted()) addBounded(target, packed.varint().toInt())
                }
                else -> throw IllegalArgumentException("Unexpected protobuf wire type $wire for policy list")
            }
        }
        return SabrContextSendingPolicyMetadata(start.toList(), stop.toList(), discard.toList())
    }

    private fun addBounded(target: MutableList<Int>, value: Int) {
        require(target.size < MAX_ENTRIES_PER_LIST) { "SabrContextSendingPolicy list exceeds entry limit" }
        target += value
    }

    private class Reader(private val bytes: ByteArray) {
        private var offset = 0
        fun exhausted() = offset == bytes.size
        fun varint(): Long {
            var result = 0L
            for (i in 0 until 10) {
                require(offset < bytes.size) { "Truncated protobuf varint" }
                val b = bytes[offset++].toInt() and 0xff
                if (i == 9) require(b <= 1) { "Protobuf varint exceeds 64 bits" }
                result = result or ((b and 0x7f).toLong() shl (i * 7))
                if ((b and 0x80) == 0) return result
            }
            throw IllegalArgumentException("Malformed protobuf varint")
        }
        fun bytes(max: Int): ByteArray {
            val length = varint()
            require(length in 0..minOf(max, bytes.size - offset).toLong()) {
                "SabrContextSendingPolicy packed field is truncated or oversized"
            }
            val count = length.toInt()
            return bytes.copyOfRange(offset, offset + count).also { offset += count }
        }
        fun skip(wire: Int) {
            when (wire) {
                0 -> varint()
                1 -> advance(8)
                2 -> {
                    val length = varint()
                    require(length in 0..(bytes.size - offset).toLong()) { "Truncated protobuf field" }
                    offset += length.toInt()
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
