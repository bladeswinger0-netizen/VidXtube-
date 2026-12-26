package app.vidxtube.core.sabr.protocol

import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction

data class SabrFormatId(
    val itag: Int? = null,
    /** uint64 retained as its raw Long bit pattern. */
    val lastModified: Long? = null,
    val xtags: String? = null
)

data class SabrByteRange(
    val legacyStart: Int? = null,
    val legacyEnd: Int? = null,
    val start: Int? = null,
    val end: Int? = null
)

/** Metadata from UMP FORMAT_INITIALIZATION_METADATA (part ID 42). */
data class FormatInitializationMetadata(
    val videoId: String? = null,
    val formatId: SabrFormatId? = null,
    val endTimeMs: Long? = null,
    val endSegmentNum: Long? = null,
    val mimeType: String? = null,
    val initSegmentRange: SabrByteRange? = null,
    val indexRange: SabrByteRange? = null,
    val field8: Long? = null,
    val endTimeTicks: Long? = null,
    val endTimeTimescale: Long? = null,
    val clipId: String? = null,
    /** Opaque serialized FormatStream bytes; deliberately not interpreted. */
    val formatStream: ByteArray? = null
)

/**
 * Bounded protobuf wire decoder for the upstream FormatInitializationMetadata
 * schema. Nested FormatId and Range fields are decoded; FormatStream stays opaque.
 */
object FormatInitializationMetadataDecoder {
    const val DEFAULT_MAX_PAYLOAD_BYTES = 1024 * 1024
    private const val MAX_NESTED_BYTES = 256 * 1024

    fun decode(
        payload: ByteArray,
        maxPayloadBytes: Int = DEFAULT_MAX_PAYLOAD_BYTES
    ): FormatInitializationMetadata {
        require(maxPayloadBytes >= 0) { "maxPayloadBytes must not be negative" }
        require(payload.size <= maxPayloadBytes) { "FormatInitializationMetadata exceeds configured limit" }
        val r = Reader(payload)
        var videoId: String? = null
        var formatId: SabrFormatId? = null
        var endTimeMs: Long? = null
        var endSegmentNum: Long? = null
        var mimeType: String? = null
        var initSegmentRange: SabrByteRange? = null
        var indexRange: SabrByteRange? = null
        var field8: Long? = null
        var endTimeTicks: Long? = null
        var endTimeTimescale: Long? = null
        var clipId: String? = null
        var formatStream: ByteArray? = null

        while (!r.exhausted()) {
            val tag = r.varint()
            require(tag in 1..Int.MAX_VALUE.toLong()) { "Invalid protobuf field tag" }
            val field = (tag ushr 3).toInt()
            val wire = (tag and 7).toInt()
            require(field > 0) { "Invalid protobuf field number" }
            when (field) {
                1 -> { r.wire(wire, 2); videoId = r.string() }
                2 -> { r.wire(wire, 2); formatId = decodeFormatId(r.bytes(MAX_NESTED_BYTES)) }
                3 -> { r.wire(wire, 0); endTimeMs = r.varint() }
                4 -> { r.wire(wire, 0); endSegmentNum = r.varint() }
                5 -> { r.wire(wire, 2); mimeType = r.string() }
                6 -> { r.wire(wire, 2); initSegmentRange = decodeRange(r.bytes(MAX_NESTED_BYTES)) }
                7 -> { r.wire(wire, 2); indexRange = decodeRange(r.bytes(MAX_NESTED_BYTES)) }
                8 -> { r.wire(wire, 0); field8 = r.varint() }
                9 -> { r.wire(wire, 0); endTimeTicks = r.varint() }
                10 -> { r.wire(wire, 0); endTimeTimescale = r.varint() }
                11 -> { r.wire(wire, 2); clipId = r.string() }
                12 -> { r.wire(wire, 2); formatStream = r.bytes(MAX_NESTED_BYTES) }
                else -> r.skip(wire)
            }
        }
        return FormatInitializationMetadata(
            videoId, formatId, endTimeMs, endSegmentNum, mimeType, initSegmentRange,
            indexRange, field8, endTimeTicks, endTimeTimescale, clipId, formatStream
        )
    }

    internal fun decodeFormatId(bytes: ByteArray): SabrFormatId {
        val r = Reader(bytes)
        var itag: Int? = null
        var lastModified: Long? = null
        var xtags: String? = null
        while (!r.exhausted()) {
            val tag = r.varint()
            require(tag in 1..Int.MAX_VALUE.toLong()) { "Invalid FormatId field tag" }
            val field = (tag ushr 3).toInt()
            val wire = (tag and 7).toInt()
            when (field) {
                1 -> { r.wire(wire, 0); itag = r.varint().toInt() }
                2 -> { r.wire(wire, 0); lastModified = r.varint() }
                3 -> { r.wire(wire, 2); xtags = r.string() }
                else -> r.skip(wire)
            }
        }
        return SabrFormatId(itag, lastModified, xtags)
    }

    private fun decodeRange(bytes: ByteArray): SabrByteRange {
        val r = Reader(bytes)
        var legacyStart: Int? = null
        var legacyEnd: Int? = null
        var start: Int? = null
        var end: Int? = null
        while (!r.exhausted()) {
            val tag = r.varint()
            require(tag in 1..Int.MAX_VALUE.toLong()) { "Invalid Range field tag" }
            val field = (tag ushr 3).toInt()
            val wire = (tag and 7).toInt()
            when (field) {
                1 -> { r.wire(wire, 0); legacyStart = r.varint().toInt() }
                2 -> { r.wire(wire, 0); legacyEnd = r.varint().toInt() }
                3 -> { r.wire(wire, 0); start = r.varint().toInt() }
                4 -> { r.wire(wire, 0); end = r.varint().toInt() }
                else -> r.skip(wire)
            }
        }
        return SabrByteRange(legacyStart, legacyEnd, start, end)
    }

    private class Reader(private val bytes: ByteArray) {
        private var offset = 0
        fun exhausted() = offset == bytes.size

        fun varint(): Long {
            var result = 0L
            for (index in 0 until 10) {
                require(offset < bytes.size) { "Truncated protobuf varint" }
                val b = bytes[offset++].toInt() and 0xff
                if (index == 9) require(b <= 1) { "Protobuf varint exceeds 64 bits" }
                result = result or ((b and 0x7f).toLong() shl (index * 7))
                if ((b and 0x80) == 0) return result
            }
            throw IllegalArgumentException("Malformed protobuf varint")
        }

        fun bytes(maxBytes: Int = MAX_NESTED_BYTES): ByteArray {
            val length = varint()
            require(length in 0..minOf(maxBytes, bytes.size - offset).toLong()) {
                "Truncated or oversized protobuf length-delimited field"
            }
            val end = offset + length.toInt()
            return bytes.copyOfRange(offset, end).also { offset = end }
        }

        fun string(): String = Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes())).toString()

        fun wire(actual: Int, expected: Int) {
            require(actual == expected) { "Unexpected protobuf wire type $actual; expected $expected" }
        }

        fun skip(wire: Int) {
            when (wire) {
                0 -> varint()
                1 -> advance(8)
                2 -> bytes()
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
