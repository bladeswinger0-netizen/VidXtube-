package app.vidxtube.core.sabr.protocol

import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets

/**
 * Server-provided scheduling metadata. playbackCookie is opaque sensitive state:
 * callers must not log it, persist it, or forward it outside an authorized SABR session.
 */
data class NextRequestPolicyMetadata(
    val targetAudioReadaheadMs: Int? = null,
    val targetVideoReadaheadMs: Int? = null,
    val maxTimeSinceLastRequestMs: Int? = null,
    val backoffTimeMs: Int? = null,
    val minAudioReadaheadMs: Int? = null,
    val minVideoReadaheadMs: Int? = null,
    val playbackCookie: ByteArray? = null,
    val videoId: String? = null,
    val sendInitialSabrRequest: Boolean? = null
)

/** Bounded decoder for video_streaming.NextRequestPolicy (UMP part 35). */
object NextRequestPolicyDecoder {
    const val DEFAULT_MAX_PAYLOAD_BYTES = 256 * 1024
    private const val MAX_PLAYBACK_COOKIE_BYTES = 64 * 1024
    private const val MAX_VIDEO_ID_BYTES = 256

    fun decode(
        payload: ByteArray,
        maxPayloadBytes: Int = DEFAULT_MAX_PAYLOAD_BYTES
    ): NextRequestPolicyMetadata {
        require(maxPayloadBytes >= 0) { "maxPayloadBytes must not be negative" }
        require(payload.size <= maxPayloadBytes) { "NextRequestPolicy exceeds configured limit" }
        val reader = Reader(payload)
        var targetAudio: Int? = null
        var targetVideo: Int? = null
        var maxSinceLast: Int? = null
        var backoff: Int? = null
        var minAudio: Int? = null
        var minVideo: Int? = null
        var cookie: ByteArray? = null
        var videoId: String? = null
        var sendInitial: Boolean? = null

        while (!reader.exhausted()) {
            val tag = reader.varint()
            require(tag in 1..Int.MAX_VALUE.toLong()) { "Invalid NextRequestPolicy field tag" }
            val field = (tag ushr 3).toInt()
            val wire = (tag and 7).toInt()
            when (field) {
                1 -> { reader.requireWire(wire, 0); targetAudio = reader.nonNegativeInt32() }
                2 -> { reader.requireWire(wire, 0); targetVideo = reader.nonNegativeInt32() }
                3 -> { reader.requireWire(wire, 0); maxSinceLast = reader.nonNegativeInt32() }
                4 -> { reader.requireWire(wire, 0); backoff = reader.nonNegativeInt32() }
                5 -> { reader.requireWire(wire, 0); minAudio = reader.nonNegativeInt32() }
                6 -> { reader.requireWire(wire, 0); minVideo = reader.nonNegativeInt32() }
                7 -> {
                    reader.requireWire(wire, 2)
                    cookie = reader.bytes(MAX_PLAYBACK_COOKIE_BYTES, "playbackCookie")
                }
                8 -> {
                    reader.requireWire(wire, 2)
                    videoId = reader.utf8(MAX_VIDEO_ID_BYTES, "videoId")
                }
                9 -> {
                    reader.requireWire(wire, 0)
                    val raw = reader.varint()
                    require(raw == 0L || raw == 1L) { "Invalid sendInitialSabrRequest boolean" }
                    sendInitial = raw == 1L
                }
                else -> reader.skip(wire)
            }
        }
        return NextRequestPolicyMetadata(
            targetAudio, targetVideo, maxSinceLast, backoff, minAudio, minVideo,
            cookie?.copyOf(), videoId, sendInitial
        )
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

        fun nonNegativeInt32(): Int {
            val raw = varint()
            require(raw in 0..Int.MAX_VALUE.toLong()) { "NextRequestPolicy int32 value out of range" }
            return raw.toInt()
        }

        fun requireWire(actual: Int, expected: Int) {
            require(actual == expected) { "Unexpected protobuf wire type $actual; expected $expected" }
        }

        fun bytes(maxBytes: Int, fieldName: String): ByteArray {
            val length = length(maxBytes, fieldName)
            return bytes.copyOfRange(offset, offset + length).also { offset += length }
        }

        fun utf8(maxBytes: Int, fieldName: String): String {
            val length = length(maxBytes, fieldName)
            val decoder = StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
            val value = decoder.decode(ByteBuffer.wrap(bytes, offset, length)).toString()
            offset += length
            return value
        }

        private fun length(maxBytes: Int, fieldName: String): Int {
            val size = varint()
            require(size in 0..maxBytes.toLong()) { "NextRequestPolicy $fieldName exceeds size limit" }
            require(size <= (bytes.size - offset).toLong()) { "Truncated NextRequestPolicy $fieldName" }
            return size.toInt()
        }

        fun skip(wire: Int) {
            when (wire) {
                0 -> varint()
                1 -> advance(8)
                2 -> {
                    val size = varint()
                    require(size in 0..(bytes.size - offset).toLong()) {
                        "Truncated protobuf length-delimited field"
                    }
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
