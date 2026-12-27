package app.vidxtube.core.sabr.media

import app.vidxtube.core.network.UmpFrameReader
import app.vidxtube.core.sabr.protocol.DecodedMediaEnd
import app.vidxtube.core.sabr.protocol.DecodedMediaHeader
import app.vidxtube.core.sabr.protocol.DecodedUmpPart
import app.vidxtube.core.sabr.protocol.UmpProtocolDecoder

/** Parts retained for a higher-level session coordinator; media bytes are emitted separately. */
data class SabrResponseBatch(
    val completedSegments: List<CompletedSabrSegment>,
    val controlParts: List<DecodedUmpPart>
)

/**
 * Incremental, bounded UMP response pipeline.
 * Joins network chunks, decodes known metadata, and assembles MEDIA sequences.
 * It does not issue HTTP requests, apply server policies, follow redirects,
 * handle tokens, or connect to Media3.
 */
class SabrUmpResponseProcessor(
    maxPartBytes: Int = UmpFrameReader.DEFAULT_MAX_PART_BYTES,
    maxBufferedFrameBytes: Int = maxPartBytes + 10,
    maxSegmentBytes: Int = SabrSegmentCollector.DEFAULT_MAX_SEGMENT_BYTES,
    maxBufferedMediaBytes: Int = SabrSegmentCollector.DEFAULT_MAX_BUFFERED_BYTES,
    maxActiveSegments: Int = SabrSegmentCollector.DEFAULT_MAX_ACTIVE_SEGMENTS
) {
    private val frameReader = UmpFrameReader(maxPartBytes, maxBufferedFrameBytes)
    private val segmentCollector = SabrSegmentCollector(maxSegmentBytes, maxBufferedMediaBytes, maxActiveSegments)

    @Synchronized
    fun feed(networkChunk: ByteArray): SabrResponseBatch {
        val completed = ArrayList<CompletedSabrSegment>()
        val controls = ArrayList<DecodedUmpPart>()
        for (frame in frameReader.feed(networkChunk)) {
            if (frame.type == SabrSegmentCollector.MEDIA_PART_ID) {
                segmentCollector.appendMedia(frame.payload)
                continue
            }
            when (val decoded = UmpProtocolDecoder.decode(frame)) {
                is DecodedMediaHeader -> segmentCollector.begin(decoded.metadata)
                is DecodedMediaEnd -> completed += segmentCollector.complete(decoded.metadata.headerId)
                else -> controls += decoded
            }
        }
        return SabrResponseBatch(completed, controls)
    }

    /** Must be called at HTTP response EOF; rejects truncated frames and segments. */
    @Synchronized
    fun finish() {
        frameReader.finish()
        segmentCollector.finish()
    }

    @Synchronized fun reset() {
        frameReader.reset()
        segmentCollector.reset()
    }

    @Synchronized fun bufferedFrameByteCount(): Int = frameReader.bufferedByteCount()
    @Synchronized fun bufferedMediaByteCount(): Int = segmentCollector.bufferedByteCount()
}
