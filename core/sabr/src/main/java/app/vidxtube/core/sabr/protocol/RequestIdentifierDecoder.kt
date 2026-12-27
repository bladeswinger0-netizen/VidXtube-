package app.vidxtube.core.sabr.protocol

import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction

/** Request token metadata. Treat token as sensitive: never log or persist it. */
data class RequestIdentifierMetadata(val token: String?)

/** Bounded decoder for video_streaming.RequestIdentifier (UMP part 52). */
object RequestIdentifierDecoder {
    const val DEFAULT_MAX_PAYLOAD_BYTES = 16 * 1024
    private const val MAX_TOKEN_BYTES = 8 * 1024

    fun decode(payload: ByteArray, maxPayloadBytes: Int = DEFAULT_MAX_PAYLOAD_BYTES): RequestIdentifierMetadata {
        require(maxPayloadBytes >= 0) { "maxPayloadBytes must not be negative" }
        require(payload.size <= maxPayloadBytes) { "RequestIdentifier exceeds configured limit" }
        val reader = Reader(payload)
        var token: String? = null
        while (!reader.exhausted()) {
            val tag = reader.varint()
            require(tag in 1..Int.MAX_VALUE.toLong()) { "Invalid RequestIdentifier field tag" }
            val field = (tag ushr 3).toInt()
            val wire = (tag and 7).toInt()
            if (field == 1) {
                reader.requireWire(wire, 2)
                token = reader.string()
            } else reader.skip(wire)
        }
        return RequestIdentifierMetadata(token)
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
        fun string(): String {
            val length = varint()
            require(length in 0..minOf(MAX_TOKEN_BYTES, bytes.size - offset).toLong()) {
                "RequestIdentifier token is truncated or oversized"
            }
            val count = length.toInt()
            val decoder = Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
            return decoder.decode(ByteBuffer.wrap(bytes, offset, count)).toString()
                .also { offset += count }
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
