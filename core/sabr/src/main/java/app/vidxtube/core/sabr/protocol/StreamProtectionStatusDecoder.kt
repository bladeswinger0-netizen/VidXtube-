package app.vidxtube.core.sabr.protocol

/** Numeric stream-protection status; this metadata does not alter playback or retry behavior. */
data class StreamProtectionStatusMetadata(
    val status: Int?,
    val maxRetries: Int?
)

/** Bounded decoder for video_streaming.StreamProtectionStatus (UMP part 58). */
object StreamProtectionStatusDecoder {
    const val DEFAULT_MAX_PAYLOAD_BYTES = 16 * 1024

    fun decode(payload: ByteArray, maxPayloadBytes: Int = DEFAULT_MAX_PAYLOAD_BYTES): StreamProtectionStatusMetadata {
        require(maxPayloadBytes >= 0) { "maxPayloadBytes must not be negative" }
        require(payload.size <= maxPayloadBytes) { "StreamProtectionStatus exceeds configured limit" }
        val reader = Reader(payload)
        var status: Int? = null
        var maxRetries: Int? = null
        while (!reader.exhausted()) {
            val tag = reader.varint()
            require(tag in 1..Int.MAX_VALUE.toLong()) { "Invalid StreamProtectionStatus field tag" }
            val field = (tag ushr 3).toInt()
            val wire = (tag and 7).toInt()
            when (field) {
                1 -> { reader.requireWire(wire, 0); status = reader.varint().toInt() }
                2 -> { reader.requireWire(wire, 0); maxRetries = reader.varint().toInt() }
                else -> reader.skip(wire)
            }
        }
        return StreamProtectionStatusMetadata(status, maxRetries)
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
        fun requireWire(actual: Int, expected: Int) {
            require(actual == expected) { "Unexpected protobuf wire type $actual; expected $expected" }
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
