package app.vidxtube.core.sabr.protocol

/**
 * TimeRange values from MediaHeader field 15.
 * uint64/int64 values are retained as their raw Long bit patterns.
 */
data class SabrTimeRange(
    val startTicks: Long? = null,
    val durationTicks: Long? = null,
    val timescale: Int? = null
)

/** Bounded protobuf decoder for video_streaming.TimeRange. */
object TimeRangeDecoder {
    const val DEFAULT_MAX_PAYLOAD_BYTES = 256 * 1024

    fun decode(
        payload: ByteArray,
        maxPayloadBytes: Int = DEFAULT_MAX_PAYLOAD_BYTES
    ): SabrTimeRange {
        require(maxPayloadBytes >= 0) { "maxPayloadBytes must not be negative" }
        require(payload.size <= maxPayloadBytes) { "TimeRange payload exceeds configured limit" }
        val reader = Reader(payload)
        var startTicks: Long? = null
        var durationTicks: Long? = null
        var timescale: Int? = null

        while (!reader.exhausted()) {
            val tag = reader.varint()
            require(tag in 1..Int.MAX_VALUE.toLong()) { "Invalid TimeRange field tag" }
            val field = (tag ushr 3).toInt()
            val wire = (tag and 7).toInt()
            when (field) {
                1 -> { reader.requireWire(wire, 0); startTicks = reader.varint() }
                2 -> { reader.requireWire(wire, 0); durationTicks = reader.varint() }
                3 -> {
                    reader.requireWire(wire, 0)
                    val value = reader.varint()
                    require(value in Int.MIN_VALUE.toLong()..Int.MAX_VALUE.toLong()) {
                        "TimeRange timescale exceeds int32"
                    }
                    timescale = value.toInt()
                }
                else -> reader.skip(wire)
            }
        }
        return SabrTimeRange(startTicks, durationTicks, timescale)
    }

    private class Reader(private val bytes: ByteArray) {
        private var offset = 0
        fun exhausted() = offset == bytes.size

        fun varint(): Long {
            var result = 0L
            for (index in 0 until 10) {
                require(offset < bytes.size) { "Truncated protobuf varint" }
                val value = bytes[offset++].toInt() and 0xff
                if (index == 9) require(value <= 1) { "Protobuf varint exceeds 64 bits" }
                result = result or ((value and 0x7f).toLong() shl (index * 7))
                if ((value and 0x80) == 0) return result
            }
            throw IllegalArgumentException("Malformed protobuf varint")
        }

        fun requireWire(actual: Int, expected: Int) {
            require(actual == expected) { "Unexpected protobuf wire type $actual; expected $expected" }
        }

        fun skip(wire: Int) {
            when (wire) {
                0 -> varint()
                1 -> advance(8)
                2 -> {
                    val length = varint()
                    require(length in 0..(bytes.size - offset).toLong()) {
                        "Truncated protobuf length-delimited field"
                    }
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
