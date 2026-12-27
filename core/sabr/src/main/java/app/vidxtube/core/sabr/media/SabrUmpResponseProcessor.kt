package app.vidxtube.core.sabr.media

import app.vidxtube.core.model.SabrPlaybackFormat
import app.vidxtube.core.network.UmpFrameReader
import app.vidxtube.core.sabr.protocol.DecodedMediaEnd
import app.vidxtube.core.sabr.protocol.DecodedMediaHeader
import app.vidxtube.core.sabr.protocol.DecodedFormatInitialization
import app.vidxtube.core.sabr.session.SabrFormatInitializationStore
import app.vidxtube.core.sabr.protocol.DecodedUmpPart
import app.vidxtube.core.sabr.protocol.DecodedSabrContextUpdate
import app.vidxtube.core.sabr.protocol.DecodedSabrContextSendingPolicy
import app.vidxtube.core.sabr.protocol.DecodedNextRequestPolicy
import app.vidxtube.core.sabr.protocol.DecodedRequestCancellationPolicy
import app.vidxtube.core.sabr.protocol.DecodedRequestIdentifier
import app.vidxtube.core.sabr.protocol.DecodedSabrRedirect
import app.vidxtube.core.sabr.session.SabrSessionContextStore
import app.vidxtube.core.sabr.session.SabrSessionPolicyStore
import app.vidxtube.core.sabr.session.SabrRequestLifecycleStore
import app.vidxtube.core.sabr.session.SabrRequestGenerationGate
import app.vidxtube.core.sabr.protocol.UmpProtocolDecoder

data class SabrResponseBatch(
    val completedSegments: List<CompletedSabrSegment>,
    val controlParts: List<DecodedUmpPart>
)

data class SabrSessionSnapshot(
    val contexts: SabrSessionContextStore.RequestSnapshot,
    val policies: SabrSessionPolicyStore.Snapshot,
    val lifecycle: SabrRequestLifecycleStore.Snapshot,
    val transport: SabrRequestGenerationGate.Snapshot,
    val formatInitializations: SabrFormatInitializationStore.Snapshot,
    val segmentIndex: List<SabrSegmentPoint>
)

/** Incremental bounded UMP response pipeline; no network policy is executed here. */
class SabrUmpResponseProcessor(
    maxPartBytes: Int = UmpFrameReader.DEFAULT_MAX_PART_BYTES,
    maxBufferedFrameBytes: Int = maxPartBytes + 10,
    maxSegmentBytes: Int = SabrSegmentCollector.DEFAULT_MAX_SEGMENT_BYTES,
    maxBufferedMediaBytes: Int = SabrSegmentCollector.DEFAULT_MAX_BUFFERED_BYTES,
    maxActiveSegments: Int = SabrSegmentCollector.DEFAULT_MAX_ACTIVE_SEGMENTS,
    private val contextStore: SabrSessionContextStore = SabrSessionContextStore(),
    private val policyStore: SabrSessionPolicyStore = SabrSessionPolicyStore(),
    private val lifecycleStore: SabrRequestLifecycleStore = SabrRequestLifecycleStore(),
    private val requestGate: SabrRequestGenerationGate = SabrRequestGenerationGate(),
    private val formatInitializationStore: SabrFormatInitializationStore = SabrFormatInitializationStore(),
    private val segmentIndex: SabrSegmentIndex = SabrSegmentIndex(),
    private val initialStreamingUrl: String? = null,
    private val allowedRedirectHosts: Set<String> = emptySet(),
    /** Binds response metadata to the active playback item when known. */
    expectedVideoId: String? = null
) {
    @Volatile private var boundVideoId: String? = expectedVideoId

    init {
        require(expectedVideoId == null || expectedVideoId.matches(Regex("[A-Za-z0-9_-]{11}"))) {
            "Expected SABR video ID is malformed"
        }
    }

    /** Bind once to the playback item; repeated binding to that same item is safe. */
    @Synchronized fun bindToVideo(videoId: String) {
        require(videoId.matches(Regex("[A-Za-z0-9_-]{11}"))) { "Expected SABR video ID is malformed" }
        val current = boundVideoId
        if (current != null && current != videoId) {
            throw IllegalArgumentException("SABR response processor is already bound to another playback video")
        }
        boundVideoId = videoId
    }

    @Synchronized fun boundVideoId(): String? = boundVideoId

    private fun validatePartVideoId(partVideoId: String?, partName: String) {
        val activeVideoId = boundVideoId
        if (activeVideoId != null && partVideoId != null && partVideoId != activeVideoId) {
            throw IllegalArgumentException("$partName belongs to a different playback video")
        }
    }
    private val frameReader = UmpFrameReader(maxPartBytes, maxBufferedFrameBytes)
    private val segmentCollector = SabrSegmentCollector(maxSegmentBytes, maxBufferedMediaBytes, maxActiveSegments)
    private val completedSegmentIndex = SabrCompletedSegmentIndex()

    @Synchronized fun feed(networkChunk: ByteArray): SabrResponseBatch {
        val completed = ArrayList<CompletedSabrSegment>()
        val controls = ArrayList<DecodedUmpPart>()
        for (frame in frameReader.feed(networkChunk)) {
            if (frame.type == SabrSegmentCollector.MEDIA_PART_ID) {
                segmentCollector.appendMedia(frame.payload)
                continue
            }
            when (val decoded = UmpProtocolDecoder.decode(frame)) {
                is DecodedMediaHeader -> {
                    validatePartVideoId(decoded.metadata.videoId, "MEDIA_HEADER")
                    segmentIndex.record(decoded.metadata)
                    segmentCollector.begin(decoded.metadata)
                }
                is DecodedMediaEnd -> {
                    val id = decoded.metadata.headerId
                    val segment = segmentCollector.complete(id, formatInitializationStore.find(segmentCollector.formatIdFor(id)))
                    completed += segment
                    completedSegmentIndex.record(segment)
                }
                is DecodedFormatInitialization -> {
                    validatePartVideoId(decoded.metadata.videoId, "FORMAT_INITIALIZATION_METADATA")
                    formatInitializationStore.accept(decoded.metadata)
                }
                is DecodedSabrContextUpdate -> contextStore.accept(decoded.metadata)
                is DecodedSabrContextSendingPolicy -> contextStore.apply(decoded.metadata)
                is DecodedNextRequestPolicy -> policyStore.acceptNextRequestPolicy(decoded.metadata)
                is DecodedRequestCancellationPolicy -> policyStore.acceptCancellationPolicy(decoded.metadata)
                is DecodedRequestIdentifier -> lifecycleStore.acceptRequestIdentifier(decoded.metadata)
                is DecodedSabrRedirect -> lifecycleStore.acceptRedirect(decoded.metadata, initialStreamingUrl, allowedRedirectHosts)
                else -> controls += decoded
            }
        }
        return SabrResponseBatch(completed, controls)
    }

    /** Merges the response's verified UMP initialization inventory into manifest formats. */
    @Synchronized fun mergeFormatInitializations(formats: List<SabrPlaybackFormat>): List<SabrPlaybackFormat> =
        formatInitializationStore.mergeInto(formats)

    @Synchronized fun snapshotForNextRequest(): SabrSessionSnapshot =
        SabrSessionSnapshot(contextStore.snapshotForRequest(), policyStore.snapshot(), lifecycleStore.snapshot(),
            requestGate.snapshot(), formatInitializationStore.snapshot(), segmentIndex.snapshot())

    @Synchronized fun resolveSeek(positionMs: Long, formatId: app.vidxtube.core.sabr.protocol.SabrFormatId? = null): SabrSeekPoint? =
        segmentIndex.resolveSeek(positionMs, formatId)

    /** Actual completed-media coverage, suitable for request-policy observations. */
    @Synchronized fun completedReadaheadMs(itag: Int, positionMs: Long): Long? =
        completedSegmentIndex.readaheadMs(itag, positionMs)

    @Synchronized fun finish() {
        frameReader.finish()
        segmentCollector.finish()
    }

    /** Reset response-local buffers while retaining server session contexts and policies. */
    /**
     * Starts a new session generation when a reload begins. In-flight transport
     * tickets are forbidden; completed segment indexes and already-buffered
     * track pipes remain intact so playback can continue at its current position.
     */
    @Synchronized fun invalidateGenerationForReload(): Long {
        val generation = requestGate.invalidateGeneration()
        frameReader.reset()
        segmentCollector.reset()
        formatInitializationStore.clear()
        return generation
    }

    @Synchronized fun prepareForNextRequest() {
        check(requestGate.snapshot().activeRequestNumber == null) {
            "Cannot reset response buffers while a transport request is active"
        }
        frameReader.reset()
        segmentCollector.reset()
    }

    @Synchronized fun reset() {
        frameReader.reset()
        segmentCollector.reset()
        contextStore.clear()
        policyStore.clear()
        lifecycleStore.clear()
        formatInitializationStore.clear()
        segmentIndex.clear()
        completedSegmentIndex.clear()
        requestGate.clear()
    }

    /**
     * Atomically abandons a failed/cancelled response. A stale callback cannot
     * clear a newer request. Session metadata is discarded because it may have
     * been updated by only a prefix of the failed response.
     */
    @Synchronized fun abortTransportRequest(ticket: SabrRequestGenerationGate.Ticket): Boolean {
        if (!requestGate.cancel(ticket)) return false
        frameReader.reset()
        segmentCollector.reset()
        contextStore.clear()
        policyStore.clear()
        lifecycleStore.clear()
        formatInitializationStore.clear()
        segmentIndex.clear()
        completedSegmentIndex.clear()
        return true
    }

    @Synchronized fun beginTransportRequest(): SabrRequestGenerationGate.Ticket = requestGate.beginRequest()
    @Synchronized fun isCurrentTransportRequest(ticket: SabrRequestGenerationGate.Ticket): Boolean = requestGate.isCurrent(ticket)
    @Synchronized fun completeTransportRequest(ticket: SabrRequestGenerationGate.Ticket): Boolean = requestGate.complete(ticket)
    @Synchronized fun cancelTransportRequest(ticket: SabrRequestGenerationGate.Ticket): Boolean = requestGate.cancel(ticket)
    @Synchronized fun bufferedFrameByteCount(): Int = frameReader.bufferedByteCount()
    @Synchronized fun bufferedMediaByteCount(): Int = segmentCollector.bufferedByteCount()
}
