package app.vidxtube.core.sabr.protocol

import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction

data class FormatSelectionConfigMetadata(
    val itags: List<Int>,
    val videoId: String?,
    val resolution: Int?
)

/** Bounded decoder for video_streaming.FormatSelectionConfig (UMP part 37). */
object FormatSelectionConfigDecoder {
    const val DEFAULT_MAX_PAYLOAD_BYTES = 256 * 1024
    private const val MAX_ITAGS = 4096
    private const val MAX_VIDEO_ID_BYTES = 256
    private const val MAX_PACKED_ITAGS_BYTES = 64 * 1024

    fun decode(payload: ByteArray, maxPayloadBytes: Int = DEFAULT_MAX_PAYLOAD_BYTES): FormatSelectionConfigMetadata {
        require(maxPayloadBytes >= 0) { "maxPayloadBytes must not be negative" }
        require(payload.size <= maxPayloadBytes) { "FormatSelectionConfig exceeds configured limit" }
        val r = Reader(payload)
        val itags = ArrayList<Int>()
        var videoId: String? = null
        var resolution: Int? = null
        while (!r.exhausted()) {
            val tag = r.varint()
            require(tag in 1..Int.MAX_VALUE.toLong()) { "Invalid FormatSelectionConfig field tag" }
            when ((tag ushr 3).toInt()) {
                2 -> when ((tag and 7).toInt()) {
                    0 -> {
                        require(itags.size < MAX_ITAGS) { "Too many format IDs" }
                        itags += r.int32()
                    }
                    2 -> {
                        val packed = Reader(r.bytes(MAX_PACKED_ITAGS_BYTES))
                        while (!packed.exhausted()) {
                            require(itags.size < MAX_ITAGS) { "Too many format IDs" }
                            itags += packed.int32()
                        }
                    }
                    else -> throw IllegalArgumentException("Unexpected itags protobuf wire type")
                }
                3 -> { r.wire((tag and 7).toInt(), 2); videoId = r.string(MAX_VIDEO_ID_BYTES) }
                4 -> { r.wire((tag and 7).toInt(), 0); resolution = r.int32() }
                else -> r.skip((tag and 7).toInt())
            }
        }
        return FormatSelectionConfigMetadata(itags.toList(), videoId, resolution)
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
        fun int32(): Int = varint().toInt()
        fun bytes(max: Int): ByteArray {
            val size = varint()
            require(size in 0..minOf(max, bytes.size - offset).toLong()) { "Truncated or oversized protobuf field" }
            val end = offset + size.toInt()
            return bytes.copyOfRange(offset, end).also { offset = end }
        }
        fun string(max: Int): String = Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes(max))).toString()
        fun wire(actual: Int, expected: Int) {
            require(actual == expected) { "Unexpected protobuf wire type $actual; expected $expected" }
        }
        fun skip(wire: Int) {
            when (wire) {
                0 -> varint()
                1 -> advance(8)
                2 -> bytes(bytes.size - offset)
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
