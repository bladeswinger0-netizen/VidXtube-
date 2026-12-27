package app.vidxtube.core.sabr.protocol

import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction

/** Metadata decoded from a UMP MEDIA_HEADER protobuf payload. */
data class MediaHeaderMetadata(
    val headerId: Int? = null,
    val videoId: String? = null,
    val itag: Int? = null,
    /** uint64 retained as its raw Long bit pattern. */
    val lmt: Long? = null,
    val xtags: String? = null,
    val segmentByteRangeStart: Long? = null,
    val compressionType: Int? = null,
    val isInitializationSegment: Boolean? = null,
    val segmentNum: Int? = null,
    val bitrateBps: Long? = null,
    val startMs: Long? = null,
    val durationMs: Long? = null,
    val formatId: SabrFormatId? = null,
    val segmentLengthBytes: Long? = null,
    /** Nested TimeRange bytes are preserved for a separately versioned decoder. */
    val timeRangePayload: ByteArray? = null,
    val segmentLmt: Long? = null,
    val offsetFromStartOfSegment: Long? = null,
    val partialBytesToReturn: Long? = null,
    val timeRange: SabrTimeRange? = null
)

/**
 * Bounded protobuf wire decoder for MediaHeader fields 1–18.
 * It does not implement SABR session negotiation or media delivery.
 */
object MediaHeaderDecoder {
    const val DEFAULT_MAX_PAYLOAD_BYTES = 1024 * 1024

    fun decode(payload: ByteArray, maxPayloadBytes: Int = DEFAULT_MAX_PAYLOAD_BYTES): MediaHeaderMetadata {
        require(maxPayloadBytes >= 0) { "maxPayloadBytes must not be negative" }
        require(payload.size <= maxPayloadBytes) { "MediaHeader payload exceeds configured limit" }
        val reader = ProtoReader(payload)
        var headerId: Int? = null
        var videoId: String? = null
        var itag: Int? = null
        var lmt: Long? = null
        var xtags: String? = null
        var segmentByteRangeStart: Long? = null
        var compressionType: Int? = null
        var isInitializationSegment: Boolean? = null
        var segmentNum: Int? = null
        var bitrateBps: Long? = null
        var startMs: Long? = null
        var durationMs: Long? = null
        var formatId: SabrFormatId? = null
        var segmentLengthBytes: Long? = null
        var timeRangePayload: ByteArray? = null
        var timeRange: SabrTimeRange? = null
        var segmentLmt: Long? = null
        var offsetFromStartOfSegment: Long? = null
        var partialBytesToReturn: Long? = null

        while (!reader.exhausted()) {
            val tag = reader.readVarint()
            require(tag in 1..Int.MAX_VALUE.toLong()) { "Invalid protobuf field tag" }
            val field = (tag ushr 3).toInt()
            val wire = (tag and 7).toInt()
            require(field > 0) { "Invalid protobuf field number" }
            when (field) {
                1 -> { reader.requireWire(wire, 0); headerId = reader.readVarint().toInt() }
                2 -> { reader.requireWire(wire, 2); videoId = reader.readString() }
                3 -> { reader.requireWire(wire, 0); itag = reader.readVarint().toInt() }
                4 -> { reader.requireWire(wire, 0); lmt = reader.readVarint() }
                5 -> { reader.requireWire(wire, 2); xtags = reader.readString() }
                6 -> { reader.requireWire(wire, 0); segmentByteRangeStart = reader.readVarint() }
                7 -> { reader.requireWire(wire, 0); compressionType = reader.readVarint().toInt() }
                8 -> { reader.requireWire(wire, 0); isInitializationSegment = reader.readVarint() != 0L }
                9 -> { reader.requireWire(wire, 0); segmentNum = reader.readVarint().toInt() }
                10 -> { reader.requireWire(wire, 0); bitrateBps = reader.readVarint() }
                11 -> { reader.requireWire(wire, 0); startMs = reader.readVarint() }
                12 -> { reader.requireWire(wire, 0); durationMs = reader.readVarint() }
                13 -> { reader.requireWire(wire, 2); formatId = FormatInitializationMetadataDecoder.decodeFormatId(reader.readBytes()) }
                14 -> { reader.requireWire(wire, 0); segmentLengthBytes = reader.readVarint() }
                15 -> {
                    reader.requireWire(wire, 2)
                    timeRangePayload = reader.readBytes()
                    timeRange = TimeRangeDecoder.decode(timeRangePayload)
                }
                16 -> { reader.requireWire(wire, 0); segmentLmt = reader.readVarint() }
                17 -> { reader.requireWire(wire, 0); offsetFromStartOfSegment = reader.readVarint() }
                18 -> { reader.requireWire(wire, 0); partialBytesToReturn = reader.readVarint() }
                else -> reader.skip(wire)
            }
        }
        return MediaHeaderMetadata(
            headerId, videoId, itag, lmt, xtags, segmentByteRangeStart, compressionType,
            isInitializationSegment, segmentNum, bitrateBps, startMs, durationMs, formatId,
            segmentLengthBytes, timeRangePayload, segmentLmt, offsetFromStartOfSegment,
            partialBytesToReturn, timeRange
        )
    }

    private class ProtoReader(private val bytes: ByteArray) {
        private var offset = 0
        fun exhausted() = offset == bytes.size

        fun readVarint(): Long {
            var result = 0L
            for (index in 0 until 10) {
                require(offset < bytes.size) { "Truncated protobuf varint" }
                val value = bytes[offset++].toInt() and 0xff
                if (index == 9) require(value <= 1) { "Protobuf varint exceeds 64 bits" }
                result = result or ((value and 0x7f).toLong() shl (index * 7))
                if ((value and 0x80) == 0) return result
            }
            error("Malformed protobuf varint")
        }

        fun readBytes(): ByteArray {
            val length = readVarint()
            require(length in 0..(bytes.size - offset).toLong()) { "Truncated protobuf length-delimited field" }
            val end = offset + length.toInt()
            return bytes.copyOfRange(offset, end).also { offset = end }
        }

        fun readString(): String = Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(readBytes())).toString()

        fun requireWire(actual: Int, expected: Int) {
            require(actual == expected) { "Unexpected protobuf wire type $actual; expected $expected" }
        }

        fun skip(wire: Int) {
            when (wire) {
                0 -> readVarint()
                1 -> advance(8)
                2 -> readBytes()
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
