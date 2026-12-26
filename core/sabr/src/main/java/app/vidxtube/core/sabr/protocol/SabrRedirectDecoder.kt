package app.vidxtube.core.sabr.protocol

import java.net.URI
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets

/** Validated redirect destination. It is metadata only and is never followed here. */
data class SabrRedirectMetadata(val url: String)

/** Bounded decoder for video_streaming.SabrRedirect (UMP part 43). */
object SabrRedirectDecoder {
    const val DEFAULT_MAX_PAYLOAD_BYTES = 256 * 1024
    const val MAX_URL_BYTES = 8192

    fun decode(payload: ByteArray, maxPayloadBytes: Int = DEFAULT_MAX_PAYLOAD_BYTES): SabrRedirectMetadata {
        require(maxPayloadBytes >= 0) { "maxPayloadBytes must not be negative" }
        require(payload.size <= maxPayloadBytes) { "SABR redirect payload exceeds configured limit" }
        val reader = Reader(payload)
        var url: String? = null
        while (!reader.exhausted()) {
            val tag = reader.varint()
            require(tag in 1..Int.MAX_VALUE.toLong()) { "Invalid SABR redirect field tag" }
            val field = (tag ushr 3).toInt()
            val wire = (tag and 7).toInt()
            when (field) {
                1 -> {
                    reader.requireWire(wire, 2)
                    url = reader.string()
                }
                else -> reader.skip(wire)
            }
        }
        val value = requireNotNull(url) { "SABR redirect URL is missing" }
        val uri = try {
            URI(value)
        } catch (error: Exception) {
            throw IllegalArgumentException("Invalid SABR redirect URI", error)
        }
        val scheme = uri.scheme?.lowercase()
        require(scheme == "http" || scheme == "https") { "SABR redirect must use HTTP or HTTPS" }
        require(!uri.host.isNullOrBlank()) { "SABR redirect host is missing or invalid" }
        require(uri.rawUserInfo == null) { "SABR redirect user-info is not permitted" }
        return SabrRedirectMetadata(value)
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
            require(length in 1..MAX_URL_BYTES.toLong()) { "SABR redirect URL length is invalid" }
            require(length <= (bytes.size - offset).toLong()) { "Truncated SABR redirect URL" }
            val decoder = StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
            val result = decoder.decode(ByteBuffer.wrap(bytes, offset, length.toInt())).toString()
            offset += length.toInt()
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
