package app.vidxtube.core.sabr.media

import app.vidxtube.core.sabr.protocol.DecodedMediaEnd
import app.vidxtube.core.sabr.protocol.DecodedMediaHeader
import app.vidxtube.core.sabr.protocol.DecodedUmpPart
import app.vidxtube.core.sabr.protocol.MediaHeaderMetadata
import app.vidxtube.core.sabr.protocol.FormatInitializationMetadata
import app.vidxtube.core.sabr.protocol.SabrFormatId
import app.vidxtube.core.sabr.protocol.OpaqueUmpPart
import java.io.ByteArrayOutputStream

/** A complete, byte-preserving media segment assembled from MEDIA parts. */
data class CompletedSabrSegment(
    val header: MediaHeaderMetadata,
    val data: ByteArray,
    val declaredLengthBytes: Long?,
    val declaredLengthMatches: Boolean?,
    val initialization: FormatInitializationMetadata? = null
)

/**
 * Reassembles interleaved UMP MEDIA payloads by their one-byte header ID.
 * MEDIA payloads begin with the header ID; remaining bytes are appended until
 * the matching MEDIA_END. No decompression or container rewriting is performed.
 */
class SabrSegmentCollector(
    private val maxSegmentBytes: Int = DEFAULT_MAX_SEGMENT_BYTES,
    private val maxBufferedBytes: Int = DEFAULT_MAX_BUFFERED_BYTES,
    private val maxActiveSegments: Int = DEFAULT_MAX_ACTIVE_SEGMENTS
) {
    private data class PendingSegment(
        val header: MediaHeaderMetadata,
        val output: ByteArrayOutputStream = ByteArrayOutputStream(),
        var size: Int = 0
    )

    private val pending = LinkedHashMap<Int, PendingSegment>()
    private var bufferedBytes = 0

    init {
        require(maxSegmentBytes > 0) { "maxSegmentBytes must be positive" }
        require(maxBufferedBytes >= maxSegmentBytes) { "maxBufferedBytes must be at least maxSegmentBytes" }
        require(maxActiveSegments in 1..256) { "maxActiveSegments must be between 1 and 256" }
    }

    @Synchronized
    fun accept(part: DecodedUmpPart): CompletedSabrSegment? = when (part) {
        is DecodedMediaHeader -> { begin(part.metadata); null }
        is DecodedMediaEnd -> complete(part.metadata.headerId)
        is OpaqueUmpPart -> {
            require(part.typeId == MEDIA_PART_ID) { "Expected UMP MEDIA part" }
            appendMedia(part.payload)
            null
        }
        else -> null
    }

    @Synchronized
    fun begin(header: MediaHeaderMetadata) {
        val id = header.headerId ?: throw IllegalArgumentException("MEDIA_HEADER is missing header ID")
        require(id in 0..255) { "MEDIA_HEADER ID must fit in one byte" }
        require(id !in pending) { "Duplicate active MEDIA_HEADER ID: $id" }
        require(pending.size < maxActiveSegments) { "Too many active UMP media segments" }
        val declared = header.segmentLengthBytes
        if (declared != null && declared >= 0L) {
            require(declared <= maxSegmentBytes.toLong()) { "Declared UMP media segment exceeds configured size limit" }
        }
        pending[id] = PendingSegment(header)
    }

    @Synchronized
    fun appendMedia(payload: ByteArray) {
        require(payload.isNotEmpty()) { "UMP MEDIA payload is missing its header ID" }
        val id = payload[0].toInt() and 0xff
        val segment = pending[id] ?: throw IllegalArgumentException("UMP MEDIA references unknown header ID: $id")
        val dataLength = payload.size - 1
        require(dataLength <= maxSegmentBytes - segment.size) { "UMP media segment exceeds configured size limit" }
        require(dataLength <= maxBufferedBytes - bufferedBytes) { "Buffered UMP media exceeds configured aggregate limit" }
        if (dataLength > 0) segment.output.write(payload, 1, dataLength)
        segment.size += dataLength
        bufferedBytes += dataLength
    }

    @Synchronized
    fun complete(headerId: Int, initialization: FormatInitializationMetadata? = null): CompletedSabrSegment {
        require(headerId in 0..255) { "MEDIA_END ID must fit in one byte" }
        val segment = pending.remove(headerId)
            ?: throw IllegalArgumentException("MEDIA_END references unknown header ID: $headerId")
        bufferedBytes -= segment.size
        val data = segment.output.toByteArray()
        val declared = segment.header.segmentLengthBytes?.takeIf { it >= 0L }
        return CompletedSabrSegment(
            header = segment.header,
            data = data,
            declaredLengthBytes = declared,
            declaredLengthMatches = declared?.let { it == data.size.toLong() },
            initialization = initialization?.copy(formatStream = initialization.formatStream?.copyOf())
        )
    }

    @Synchronized
    fun formatIdFor(headerId: Int): SabrFormatId? = pending[headerId]?.header?.formatId

    @Synchronized
    fun finish() {
        check(pending.isEmpty()) { "UMP response ended with ${pending.size} incomplete media segment(s)" }
    }

    @Synchronized
    fun reset() {
        pending.clear()
        bufferedBytes = 0
    }

    @Synchronized fun activeSegmentCount(): Int = pending.size
    @Synchronized fun bufferedByteCount(): Int = bufferedBytes

    companion object {
        const val MEDIA_PART_ID = 21
        const val DEFAULT_MAX_SEGMENT_BYTES = 16 * 1024 * 1024
        const val DEFAULT_MAX_BUFFERED_BYTES = 32 * 1024 * 1024
        const val DEFAULT_MAX_ACTIVE_SEGMENTS = 32
    }
}
