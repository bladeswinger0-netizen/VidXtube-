package app.vidxtube.core.sabr.protocol

import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction

data class SabrLiveMetadata(
    val broadcastId: String? = null,
    val headSequenceNumber: Long? = null,
    val headTimeMs: Long? = null,
    val wallTimeMs: Long? = null,
    val videoId: String? = null,
    val postLiveDvr: Boolean? = null,
    val headM: Long? = null,
    val minSeekableTimeTicks: Long? = null,
    val minSeekableTimescale: Int? = null,
    val maxSeekableTimeTicks: Long? = null,
    val maxSeekableTimescale: Int? = null
)

/** Bounded decoder for video_streaming.SabrLiveMetadata (UMP part 31). */
object SabrLiveMetadataDecoder {
    const val DEFAULT_MAX_PAYLOAD_BYTES = 256 * 1024
    private const val MAX_BROADCAST_ID_BYTES = 512
    private const val MAX_VIDEO_ID_BYTES = 256

    fun decode(payload: ByteArray, maxPayloadBytes: Int = DEFAULT_MAX_PAYLOAD_BYTES): SabrLiveMetadata {
        require(maxPayloadBytes >= 0) { "maxPayloadBytes must not be negative" }
        require(payload.size <= maxPayloadBytes) { "SabrLiveMetadata exceeds configured limit" }
        val reader = Reader(payload)
        var broadcastId: String? = null
        var headSequenceNumber: Long? = null
        var headTimeMs: Long? = null
        var wallTimeMs: Long? = null
        var videoId: String? = null
        var postLiveDvr: Boolean? = null
        var headM: Long? = null
        var minSeekableTimeTicks: Long? = null
        var minSeekableTimescale: Int? = null
        var maxSeekableTimeTicks: Long? = null
        var maxSeekableTimescale: Int? = null
        while (!reader.exhausted()) {
            val tag = reader.varint()
            require(tag in 1..Int.MAX_VALUE.toLong()) { "Invalid SabrLiveMetadata field tag" }
            val field = (tag ushr 3).toInt()
            val wire = (tag and 7).toInt()
            when (field) {
                1 -> { reader.requireWire(wire, 2); broadcastId = reader.string(MAX_BROADCAST_ID_BYTES) }
                3 -> { reader.requireWire(wire, 0); headSequenceNumber = reader.varint() }
                4 -> { reader.requireWire(wire, 0); headTimeMs = reader.varint() }
                5 -> { reader.requireWire(wire, 0); wallTimeMs = reader.varint() }
                6 -> { reader.requireWire(wire, 2); videoId = reader.string(MAX_VIDEO_ID_BYTES) }
                8 -> {
                    reader.requireWire(wire, 0)
                    val value = reader.varint()
                    require(value == 0L || value == 1L) { "Invalid post_live_dvr boolean" }
                    postLiveDvr = value == 1L
                }
                10 -> { reader.requireWire(wire, 0); headM = reader.varint() }
                12 -> { reader.requireWire(wire, 0); minSeekableTimeTicks = reader.varint() }
                13 -> { reader.requireWire(wire, 0); minSeekableTimescale = reader.varint().toInt() }
                14 -> { reader.requireWire(wire, 0); maxSeekableTimeTicks = reader.varint() }
                15 -> { reader.requireWire(wire, 0); maxSeekableTimescale = reader.varint().toInt() }
                else -> reader.skip(wire)
            }
        }
        return SabrLiveMetadata(
            broadcastId, headSequenceNumber, headTimeMs, wallTimeMs, videoId, postLiveDvr,
            headM, minSeekableTimeTicks, minSeekableTimescale, maxSeekableTimeTicks, maxSeekableTimescale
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
        fun requireWire(actual: Int, expected: Int) {
            require(actual == expected) { "Unexpected protobuf wire type $actual; expected $expected" }
        }
        fun string(maxBytes: Int): String {
            val length = varint()
            require(length in 0..minOf(maxBytes, bytes.size - offset).toLong()) {
                "SabrLiveMetadata string is truncated or oversized"
            }
            val count = length.toInt()
            val decoder = Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
            val value = decoder.decode(ByteBuffer.wrap(bytes, offset, count)).toString()
            offset += count
            return value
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
