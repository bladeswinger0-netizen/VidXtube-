package app.vidxtube.core.sabr.protocol

/** Numeric seek-source enum is retained without assigning unverified labels. */
data class SabrSeekMetadata(
    val seekMediaTime: Long?,
    val seekMediaTimescale: Int?,
    val seekSource: Int?
)

/** Bounded decoder for video_streaming.SabrSeek (UMP part 45). */
object SabrSeekDecoder {
    const val DEFAULT_MAX_PAYLOAD_BYTES = 64 * 1024

    fun decode(payload: ByteArray, maxPayloadBytes: Int = DEFAULT_MAX_PAYLOAD_BYTES): SabrSeekMetadata {
        require(maxPayloadBytes >= 0) { "maxPayloadBytes must not be negative" }
        require(payload.size <= maxPayloadBytes) { "SabrSeek exceeds configured limit" }
        val reader = Reader(payload)
        var mediaTime: Long? = null
        var timescale: Int? = null
        var source: Int? = null
        while (!reader.exhausted()) {
            val tag = reader.varint()
            require(tag in 1..Int.MAX_VALUE.toLong()) { "Invalid SabrSeek field tag" }
            val field = (tag ushr 3).toInt()
            val wire = (tag and 7).toInt()
            when (field) {
                1 -> { reader.requireWire(wire, 0); mediaTime = reader.varint() }
                2 -> { reader.requireWire(wire, 0); timescale = reader.varint().toInt() }
                3 -> { reader.requireWire(wire, 0); source = reader.varint().toInt() }
                else -> reader.skip(wire)
            }
        }
        return SabrSeekMetadata(mediaTime, timescale, source)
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
