package app.vidxtube.core.sabr.session

import app.vidxtube.core.sabr.protocol.NextRequestPolicyMetadata
import app.vidxtube.core.sabr.protocol.RequestCancellationPolicyMetadata

/** Passive, bounded metadata store. It never schedules or cancels network work. */
class SabrSessionPolicyStore {
    data class NextRequestSnapshot(
        val targetAudioReadaheadMs: Int?, val targetVideoReadaheadMs: Int?,
        val maxTimeSinceLastRequestMs: Int?, val backoffTimeMs: Int?,
        val minAudioReadaheadMs: Int?, val minVideoReadaheadMs: Int?,
        val videoId: String?, val sendInitialSabrRequest: Boolean?
    )
    data class CancellationItemSnapshot(
        val unknownField1: Int?, val unknownField2: Int?, val minReadaheadMs: Int?
    )
    data class CancellationSnapshot(
        val policyEnforcementIntervalMs: Int?,
        val items: List<CancellationItemSnapshot>,
        val noDataTimeoutMs: Int?
    )
    data class Snapshot(
        val nextRequest: NextRequestSnapshot?,
        val cancellation: CancellationSnapshot?
    )

    private var nextRequest: NextRequestSnapshot? = null
    private var cancellation: CancellationSnapshot? = null

    @Synchronized
    fun acceptNextRequestPolicy(policy: NextRequestPolicyMetadata) {
        val timings = listOf(policy.targetAudioReadaheadMs, policy.targetVideoReadaheadMs,
            policy.maxTimeSinceLastRequestMs, policy.backoffTimeMs,
            policy.minAudioReadaheadMs, policy.minVideoReadaheadMs)
        require(timings.all { it == null || it >= 0 }) { "SABR timing values must be non-negative" }
        require(policy.videoId == null || policy.videoId.toByteArray(Charsets.UTF_8).size <= MAX_VIDEO_ID_BYTES) {
            "SABR video ID exceeds size limit"
        }
        // playbackCookie is deliberately discarded and cannot appear in a snapshot.
        nextRequest = NextRequestSnapshot(
            policy.targetAudioReadaheadMs, policy.targetVideoReadaheadMs,
            policy.maxTimeSinceLastRequestMs, policy.backoffTimeMs,
            policy.minAudioReadaheadMs, policy.minVideoReadaheadMs,
            policy.videoId, policy.sendInitialSabrRequest
        )
    }

    @Synchronized
    fun acceptCancellationPolicy(policy: RequestCancellationPolicyMetadata) {
        require(policy.policyEnforcementIntervalMs == null || policy.policyEnforcementIntervalMs >= 0)
        require(policy.noDataTimeoutMs == null || policy.noDataTimeoutMs >= 0)
        require(policy.items.size <= MAX_CANCELLATION_ITEMS) { "Too many cancellation policy items" }
        require(policy.items.all { it.minReadaheadMs == null || it.minReadaheadMs >= 0 })
        cancellation = CancellationSnapshot(
            policy.policyEnforcementIntervalMs,
            policy.items.map { CancellationItemSnapshot(it.unknownField1, it.unknownField2, it.minReadaheadMs) },
            policy.noDataTimeoutMs
        )
    }

    @Synchronized
    fun snapshot(): Snapshot = Snapshot(nextRequest, cancellation?.copy(items = cancellation!!.items.toList()))

    @Synchronized
    fun clear() {
        nextRequest = null
        cancellation = null
    }

    companion object {
        const val MAX_VIDEO_ID_BYTES = 256
        const val MAX_CANCELLATION_ITEMS = 1_024
    }
}
