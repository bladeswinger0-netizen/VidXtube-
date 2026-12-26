package app.vidxtube.core.sabr.protocol

data class SnackbarMessageMetadata(val id: Int?)

/** Bounded decoder for video_streaming.SnackbarMessage (UMP part 67). */
object SnackbarMessageDecoder {
    const val DEFAULT_MAX_PAYLOAD_BYTES = 4 * 1024

    fun decode(payload: ByteArray, maxPayloadBytes: Int = DEFAULT_MAX_PAYLOAD_BYTES): SnackbarMessageMetadata {
        require(maxPayloadBytes >= 0) { "maxPayloadBytes must not be negative" }
        require(payload.size <= maxPayloadBytes) { "SnackbarMessage exceeds configured limit" }
        val reader = Reader(payload)
        var id: Int? = null
        while (!reader.exhausted()) {
            val tag = reader.varint()
            require(tag in 1..Int.MAX_VALUE.toLong()) { "Invalid SnackbarMessage field tag" }
            val field = (tag ushr 3).toInt()
            val wire = (tag and 7).toInt()
            if (field == 1) {
                require(wire == 0) { "SnackbarMessage ID has wrong wire type" }
                id = reader.varint().toInt()
            } else reader.skip(wire)
        }
        return SnackbarMessageMetadata(id)
    }

    private class Reader(private val bytes: ByteArray) {
        private var offset = 0
        fun exhausted() = offset == bytes.size
        fun varint(): Long {
            var value = 0L
            for (i in 0 until 10) {
                require(offset < bytes.size) { "Truncated protobuf varint" }
                val b = bytes[offset++].toInt() and 0xff
                if (i == 9) require(b <= 1) { "Protobuf varint exceeds 64 bits" }
                value = value or ((b and 0x7f).toLong() shl (i * 7))
                if (b and 0x80 == 0) return value
            }
            throw IllegalArgumentException("Malformed protobuf varint")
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
