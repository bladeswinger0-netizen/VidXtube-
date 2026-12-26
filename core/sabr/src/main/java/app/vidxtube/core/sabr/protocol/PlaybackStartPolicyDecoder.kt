package app.vidxtube.core.sabr.protocol

import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction

data class SabrMinReadaheadPolicy(
    val minReadaheadMs: Int? = null,
    val minBandwidthBytesPerSec: Int? = null
)

data class PlaybackStartPolicyMetadata(
    val startMinReadaheadPolicy: SabrMinReadaheadPolicy? = null,
    val resumeMinReadaheadPolicy: SabrMinReadaheadPolicy? = null,
    val videoId: String? = null,
    val startTimeoutMs: Int? = null,
    val resumeTimeoutMs: Int? = null
)

/** Bounded metadata decoder for video_streaming.PlaybackStartPolicy (UMP part 47). */
object PlaybackStartPolicyDecoder {
    const val DEFAULT_MAX_PAYLOAD_BYTES = 256 * 1024
    private const val MAX_NESTED_BYTES = 16 * 1024
    private const val MAX_VIDEO_ID_BYTES = 256

    fun decode(payload: ByteArray, maxPayloadBytes: Int = DEFAULT_MAX_PAYLOAD_BYTES): PlaybackStartPolicyMetadata {
        require(maxPayloadBytes >= 0) { "maxPayloadBytes must not be negative" }
        require(payload.size <= maxPayloadBytes) { "PlaybackStartPolicy exceeds configured limit" }
        val r = Reader(payload)
        var start: SabrMinReadaheadPolicy? = null
        var resume: SabrMinReadaheadPolicy? = null
        var videoId: String? = null
        var startTimeout: Int? = null
        var resumeTimeout: Int? = null
        while (!r.exhausted()) {
            val tag = r.varint()
            require(tag in 1..Int.MAX_VALUE.toLong()) { "Invalid PlaybackStartPolicy field tag" }
            val field = (tag ushr 3).toInt()
            val wire = (tag and 7).toInt()
            when (field) {
                1 -> { r.wire(wire, 2); start = decodeMinReadahead(r.bytes(MAX_NESTED_BYTES)) }
                2 -> { r.wire(wire, 2); resume = decodeMinReadahead(r.bytes(MAX_NESTED_BYTES)) }
                3 -> { r.wire(wire, 2); videoId = r.string(MAX_VIDEO_ID_BYTES) }
                4 -> { r.wire(wire, 0); startTimeout = r.nonNegativeInt32() }
                5 -> { r.wire(wire, 0); resumeTimeout = r.nonNegativeInt32() }
                else -> r.skip(wire)
            }
        }
        return PlaybackStartPolicyMetadata(start, resume, videoId, startTimeout, resumeTimeout)
    }

    private fun decodeMinReadahead(bytes: ByteArray): SabrMinReadaheadPolicy {
        val r = Reader(bytes)
        var minBandwidth: Int? = null
        var minReadahead: Int? = null
        while (!r.exhausted()) {
            val tag = r.varint()
            require(tag in 1..Int.MAX_VALUE.toLong()) { "Invalid MinReadaheadPolicy field tag" }
            val field = (tag ushr 3).toInt()
            val wire = (tag and 7).toInt()
            when (field) {
                1 -> { r.wire(wire, 0); minBandwidth = r.nonNegativeInt32() }
                2 -> { r.wire(wire, 0); minReadahead = r.nonNegativeInt32() }
                else -> r.skip(wire)
            }
        }
        return SabrMinReadaheadPolicy(minReadahead, minBandwidth)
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
        fun nonNegativeInt32(): Int {
            val value = varint()
            require(value in 0..Int.MAX_VALUE.toLong()) { "PlaybackStartPolicy int32 value out of range" }
            return value.toInt()
        }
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
