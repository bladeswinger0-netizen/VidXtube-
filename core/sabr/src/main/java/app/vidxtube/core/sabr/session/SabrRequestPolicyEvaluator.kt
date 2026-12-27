package app.vidxtube.core.sabr.session

/**
 * Inputs sampled by the future round scheduler. Readahead values are measured
 * from parsed media timestamps, never estimated from bitrate or byte counts.
 */
data class SabrRequestObservation(
    val audioReadaheadMs: Long?,
    val videoReadaheadMs: Long?,
    val elapsedSinceLastRequestMs: Long,
    val initialRequest: Boolean = false
) {
    init {
        require(audioReadaheadMs == null || audioReadaheadMs >= 0L)
        require(videoReadaheadMs == null || videoReadaheadMs >= 0L)
        require(elapsedSinceLastRequestMs >= 0L)
    }
}

enum class SabrRequestDecision {
    REQUEST_INITIAL,
    REQUEST_FOR_AUDIO_READAHEAD,
    REQUEST_FOR_VIDEO_READAHEAD,
    REQUEST_FOR_MAX_REQUEST_INTERVAL,
    SUPPRESS_INITIAL_REQUEST,
    WAIT_FOR_BACKOFF,
    WAIT_FOR_MORE_READAHEAD_DATA
}

/**
 * Deterministic interpretation of the known NextRequestPolicy fields.
 *
 * This class does not perform I/O or infer semantics for undocumented
 * RequestCancellationPolicy item fields. The round scheduler must call it
 * with actual timeline-derived readahead and remain responsible for transport.
 */
object SabrRequestPolicyEvaluator {
    fun evaluate(
        policy: SabrSessionPolicyStore.NextRequestSnapshot?,
        observation: SabrRequestObservation
    ): SabrRequestDecision {
        if (observation.initialRequest) {
            if (policy?.sendInitialSabrRequest == false) {
                return SabrRequestDecision.SUPPRESS_INITIAL_REQUEST
            }
            return SabrRequestDecision.REQUEST_INITIAL
        }

        val backoffMs = policy?.backoffTimeMs?.toLong()
        if (backoffMs != null && observation.elapsedSinceLastRequestMs < backoffMs) {
            return SabrRequestDecision.WAIT_FOR_BACKOFF
        }

        val audioTarget = policy?.targetAudioReadaheadMs?.toLong()
        if (audioTarget != null) {
            val audio = observation.audioReadaheadMs
            if (audio != null && audio < audioTarget) {
                return SabrRequestDecision.REQUEST_FOR_AUDIO_READAHEAD
            }
        }

        val videoTarget = policy?.targetVideoReadaheadMs?.toLong()
        if (videoTarget != null) {
            val video = observation.videoReadaheadMs
            if (video != null && video < videoTarget) {
                return SabrRequestDecision.REQUEST_FOR_VIDEO_READAHEAD
            }
        }

        val maxInterval = policy?.maxTimeSinceLastRequestMs?.toLong()
        if (maxInterval != null && observation.elapsedSinceLastRequestMs >= maxInterval) {
            return SabrRequestDecision.REQUEST_FOR_MAX_REQUEST_INTERVAL
        }

        return SabrRequestDecision.WAIT_FOR_MORE_READAHEAD_DATA
    }

    /** True only when the documented no-data timeout has actually elapsed. */
    fun shouldCancelForNoData(
        policy: SabrSessionPolicyStore.CancellationSnapshot?,
        elapsedSinceLastDataMs: Long
    ): Boolean {
        require(elapsedSinceLastDataMs >= 0L)
        val timeout = policy?.noDataTimeoutMs ?: return false
        return elapsedSinceLastDataMs >= timeout.toLong()
    }
}
