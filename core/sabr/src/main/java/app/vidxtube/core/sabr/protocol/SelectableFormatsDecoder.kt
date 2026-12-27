package app.vidxtube.core.sabr.protocol

import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction

data class SelectableFormatMetadata(val formatId: SabrFormatId?)

data class SelectableFormatsMetadata(
    val selectableVideoFormatIds: List<SabrFormatId>,
    val selectableAudioFormatIds: List<SabrFormatId>,
    val videoId: String?,
    val selectableVideoFormats: List<SelectableFormatMetadata>,
    val selectableAudioFormats: List<SelectableFormatMetadata>,
    val selectableCaptionFormats: List<SelectableFormatMetadata>,
    val restrictedFormats: List<SelectableFormatMetadata>
)

/** Bounded decoder for video_streaming.SelectableFormats (UMP part 51). */
object SelectableFormatsDecoder {
    const val DEFAULT_MAX_PAYLOAD_BYTES = 512 * 1024
    private const val MAX_ENTRIES_PER_LIST = 1024
    private const val MAX_FORMAT_ID_BYTES = 4096
    private const val MAX_WRAPPER_BYTES = 8192
    private const val MAX_VIDEO_ID_BYTES = 256

    fun decode(payload: ByteArray, maxPayloadBytes: Int = DEFAULT_MAX_PAYLOAD_BYTES): SelectableFormatsMetadata {
        require(maxPayloadBytes >= 0) { "maxPayloadBytes must not be negative" }
        require(payload.size <= maxPayloadBytes) { "SelectableFormats exceeds configured limit" }
        val r = Reader(payload)
        val videoIds = ArrayList<SabrFormatId>()
        val audioIds = ArrayList<SabrFormatId>()
        val videoFormats = ArrayList<SelectableFormatMetadata>()
        val audioFormats = ArrayList<SelectableFormatMetadata>()
        val captionFormats = ArrayList<SelectableFormatMetadata>()
        val restrictedFormats = ArrayList<SelectableFormatMetadata>()
        var videoId: String? = null

        while (!r.exhausted()) {
            val tag = r.varint()
            require(tag in 1..Int.MAX_VALUE.toLong()) { "Invalid SelectableFormats field tag" }
            val field = (tag ushr 3).toInt()
            val wire = (tag and 7).toInt()
            when (field) {
                1 -> { r.wire(wire, 2); addBounded(videoIds, FormatInitializationMetadataDecoder.decodeFormatId(r.bytes(MAX_FORMAT_ID_BYTES))) }
                2 -> { r.wire(wire, 2); addBounded(audioIds, FormatInitializationMetadataDecoder.decodeFormatId(r.bytes(MAX_FORMAT_ID_BYTES))) }
                3 -> { r.wire(wire, 2); videoId = r.string(MAX_VIDEO_ID_BYTES) }
                4 -> { r.wire(wire, 2); addBounded(videoFormats, decodeWrapper(r.bytes(MAX_WRAPPER_BYTES))) }
                5 -> { r.wire(wire, 2); addBounded(audioFormats, decodeWrapper(r.bytes(MAX_WRAPPER_BYTES))) }
                6 -> { r.wire(wire, 2); addBounded(captionFormats, decodeWrapper(r.bytes(MAX_WRAPPER_BYTES))) }
                7 -> { r.wire(wire, 2); addBounded(restrictedFormats, decodeWrapper(r.bytes(MAX_WRAPPER_BYTES))) }
                else -> r.skip(wire)
            }
        }
        return SelectableFormatsMetadata(
            videoIds.toList(), audioIds.toList(), videoId, videoFormats.toList(),
            audioFormats.toList(), captionFormats.toList(), restrictedFormats.toList()
        )
    }

    private fun <T> addBounded(list: MutableList<T>, value: T) {
        require(list.size < MAX_ENTRIES_PER_LIST) { "SelectableFormats list exceeds entry limit" }
        list += value
    }

    private fun decodeWrapper(bytes: ByteArray): SelectableFormatMetadata {
        val r = Reader(bytes)
        var formatId: SabrFormatId? = null
        while (!r.exhausted()) {
            val tag = r.varint()
            require(tag in 1..Int.MAX_VALUE.toLong()) { "Invalid SelectableFormat field tag" }
            val field = (tag ushr 3).toInt()
            val wire = (tag and 7).toInt()
            if (field == 1) {
                r.wire(wire, 2)
                formatId = FormatInitializationMetadataDecoder.decodeFormatId(r.bytes(MAX_FORMAT_ID_BYTES))
            } else {
                r.skip(wire)
            }
        }
        return SelectableFormatMetadata(formatId)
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
