package app.vidxtube.core.sabr.protocol

import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets

/** Typed SABR error metadata. The message is untrusted and must not be logged verbatim. */
data class SabrErrorMetadata(
    val type: String? = null,
    val code: Int? = null
)

/** Bounded decoder for video_streaming.SabrError (UMP part 44). */
object SabrErrorDecoder {
    const val DEFAULT_MAX_PAYLOAD_BYTES = 256 * 1024
    private const val MAX_TYPE_BYTES = 4096

    fun decode(payload: ByteArray, maxPayloadBytes: Int = DEFAULT_MAX_PAYLOAD_BYTES): SabrErrorMetadata {
        require(maxPayloadBytes >= 0) { "maxPayloadBytes must not be negative" }
        require(payload.size <= maxPayloadBytes) { "SABR error payload exceeds configured limit" }
        val reader = Reader(payload)
        var type: String? = null
        var code: Int? = null
        while (!reader.exhausted()) {
            val tag = reader.varint()
            require(tag in 1..Int.MAX_VALUE.toLong()) { "Invalid SABR error field tag" }
            val field = (tag ushr 3).toInt()
            val wire = (tag and 7).toInt()
            when (field) {
                1 -> {
                    reader.requireWire(wire, 2)
                    type = reader.string()
                }
                2 -> {
                    reader.requireWire(wire, 0)
                    val raw = reader.varint()
                    require(raw in Int.MIN_VALUE.toLong()..Int.MAX_VALUE.toLong()) {
                        "SABR error code exceeds int32"
                    }
                    code = raw.toInt()
                }
                else -> reader.skip(wire)
            }
        }
        return SabrErrorMetadata(type, code)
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

        fun string(): String {
            val length = varint()
            require(length in 0..MAX_TYPE_BYTES.toLong()) { "SABR error type exceeds string limit" }
            require(length <= (bytes.size - offset).toLong()) { "Truncated SABR error type" }
            val end = offset + length.toInt()
            val decoder = StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
            val result = decoder.decode(ByteBuffer.wrap(bytes, offset, length.toInt())).toString()
            offset = end
            return result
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
