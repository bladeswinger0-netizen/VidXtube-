package app.vidxtube.core.sabr.media

import app.vidxtube.core.network.UmpFrameReader
import app.vidxtube.core.sabr.protocol.DecodedMediaEnd
import app.vidxtube.core.sabr.protocol.DecodedMediaHeader
import app.vidxtube.core.sabr.protocol.DecodedUmpPart
import app.vidxtube.core.sabr.protocol.DecodedSabrContextUpdate
import app.vidxtube.core.sabr.protocol.DecodedSabrContextSendingPolicy
import app.vidxtube.core.sabr.session.SabrSessionContextStore
import app.vidxtube.core.sabr.protocol.UmpProtocolDecoder

/** Parts retained for a higher-level session coordinator; media bytes are emitted separately. */
data class SabrResponseBatch(
    val completedSegments: List<CompletedSabrSegment>,
    val controlParts: List<DecodedUmpPart>
)

/**
 * Incremental, bounded UMP response pipeline.
 * Joins network chunks, decodes known metadata, and assembles MEDIA sequences.
 * Verified context update/send-policy parts are applied to a bounded in-memory store.
 * It does not issue HTTP requests, schedule/cancel requests, follow redirects,
 * handle playback cookies/tokens, or connect to Media3.
 */
class SabrUmpResponseProcessor(
    maxPartBytes: Int = UmpFrameReader.DEFAULT_MAX_PART_BYTES,
    maxBufferedFrameBytes: Int = maxPartBytes + 10,
    maxSegmentBytes: Int = SabrSegmentCollector.DEFAULT_MAX_SEGMENT_BYTES,
    maxBufferedMediaBytes: Int = SabrSegmentCollector.DEFAULT_MAX_BUFFERED_BYTES,
    maxActiveSegments: Int = SabrSegmentCollector.DEFAULT_MAX_ACTIVE_SEGMENTS,
    private val contextStore: SabrSessionContextStore = SabrSessionContextStore()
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
                is DecodedSabrContextUpdate -> contextStore.accept(decoded.metadata)
                is DecodedSabrContextSendingPolicy -> contextStore.apply(decoded.metadata)
                else -> controls += decoded
            }
        }
        return SabrResponseBatch(completed, controls)
    }

    /** Snapshot to attach explicitly to the next VideoPlaybackAbrRequest. */
    @Synchronized
    fun snapshotForNextRequest(): SabrSessionContextStore.RequestSnapshot =
        contextStore.snapshotForRequest()

    /** Must be called at HTTP response EOF; rejects truncated frames and segments. */
    @Synchronized
    fun finish() {
        frameReader.finish()
        segmentCollector.finish()
    }

    @Synchronized fun reset() {
        frameReader.reset()
        segmentCollector.reset()
        contextStore.clear()
    }

    @Synchronized fun bufferedFrameByteCount(): Int = frameReader.bufferedByteCount()
    @Synchronized fun bufferedMediaByteCount(): Int = segmentCollector.bufferedByteCount()
}
