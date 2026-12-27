package app.vidxtube.core.sabr.protocol

/** Format identifiers the server reports as eligible for cache reuse. */
data class AllowedCachedFormatsMetadata(val formats: List<SabrFormatId>)

/** Bounded decoder for video_streaming.AllowedCachedFormats (UMP part 48). */
object AllowedCachedFormatsDecoder {
    const val DEFAULT_MAX_PAYLOAD_BYTES = 256 * 1024
    private const val MAX_FORMATS = 1024
    private const val MAX_FORMAT_ID_BYTES = 4096

    fun decode(payload: ByteArray, maxPayloadBytes: Int = DEFAULT_MAX_PAYLOAD_BYTES): AllowedCachedFormatsMetadata {
        require(maxPayloadBytes >= 0) { "maxPayloadBytes must not be negative" }
        require(payload.size <= maxPayloadBytes) { "AllowedCachedFormats exceeds configured limit" }
        val r = Reader(payload)
        val formats = ArrayList<SabrFormatId>()
        while (!r.exhausted()) {
            val tag = r.varint()
            require(tag in 1..Int.MAX_VALUE.toLong()) { "Invalid AllowedCachedFormats field tag" }
            val field = (tag ushr 3).toInt()
            val wire = (tag and 7).toInt()
            if (field == 1) {
                require(wire == 2) { "Unexpected FormatId wire type $wire" }
                require(formats.size < MAX_FORMATS) { "AllowedCachedFormats contains too many entries" }
                formats += FormatInitializationMetadataDecoder.decodeFormatId(r.bytes(MAX_FORMAT_ID_BYTES))
            } else {
                r.skip(wire)
            }
        }
        return AllowedCachedFormatsMetadata(formats.toList())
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
            val size = varint()
            require(size in 0..minOf(max, bytes.size - offset).toLong()) { "Truncated or oversized FormatId" }
            val end = offset + size.toInt()
            return bytes.copyOfRange(offset, end).also { offset = end }
        }
        fun skip(wire: Int) {
            when (wire) {
                0 -> varint()
                1 -> advance(8)
                2 -> {
                    val size = varint()
                    require(size in 0..(bytes.size - offset).toLong()) { "Truncated protobuf field" }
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
