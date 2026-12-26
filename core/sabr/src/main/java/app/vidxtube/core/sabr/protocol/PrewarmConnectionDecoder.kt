package app.vidxtube.core.sabr.protocol

import java.net.URI
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction

data class PrewarmConnectionMetadata(val url: String?)

/** Bounded decoder for video_streaming.PrewarmConnection (UMP part 65). */
object PrewarmConnectionDecoder {
    const val DEFAULT_MAX_PAYLOAD_BYTES = 16 * 1024
    const val MAX_URL_BYTES = 8 * 1024

    fun decode(payload: ByteArray, maxPayloadBytes: Int = DEFAULT_MAX_PAYLOAD_BYTES): PrewarmConnectionMetadata {
        require(maxPayloadBytes >= 0) { "maxPayloadBytes must not be negative" }
        require(payload.size <= maxPayloadBytes) { "PrewarmConnection exceeds configured limit" }
        val reader = Reader(payload)
        var url: String? = null
        while (!reader.exhausted()) {
            val tag = reader.varint()
            require(tag in 1..Int.MAX_VALUE.toLong()) { "Invalid PrewarmConnection field tag" }
            val field = (tag ushr 3).toInt()
            val wire = (tag and 7).toInt()
            if (field == 1) {
                require(wire == 2) { "PrewarmConnection URL has wrong wire type" }
                url = reader.string()
            } else reader.skip(wire)
        }
        url?.let { value ->
            val uri = try { URI(value) } catch (error: Exception) {
                throw IllegalArgumentException("Invalid prewarm URL", error)
            }
            require(uri.scheme.equals("http", true) || uri.scheme.equals("https", true)) {
                "Prewarm URL must use HTTP or HTTPS"
            }
            require(!uri.host.isNullOrBlank() && uri.rawUserInfo == null) {
                "Prewarm URL host is invalid or user-info is present"
            }
        }
        return PrewarmConnectionMetadata(url)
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
        fun string(): String {
            val length = varint()
            require(length in 1..minOf(MAX_URL_BYTES, bytes.size - offset).toLong()) {
                "Prewarm URL is truncated, empty or oversized"
            }
            val count = length.toInt()
            val decoder = Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
            val result = decoder.decode(ByteBuffer.wrap(bytes, offset, count)).toString()
            offset += count
            return result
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
