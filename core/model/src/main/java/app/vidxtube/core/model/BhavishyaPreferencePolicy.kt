package app.vidxtube.core.model

enum class BhavishyaDomain { VIDEO, AUDIO }
enum class BhavishyaFeedback(val weight: Int) { MORE(1), LESS(-1) }

data class BhavishyaSignal(
    val domain: BhavishyaDomain,
    val contentId: String,
    val creatorId: String?,
    val feedback: BhavishyaFeedback
)

data class BhavishyaCandidate<T>(
    val value: T,
    val domain: BhavishyaDomain,
    val contentId: String,
    val creatorId: String?
)

/**
 * Deterministic, local preference ranking driven only by explicit user feedback.
 * It deliberately does not consume impressions, watch time, view counts,
 * inferred mood, inferred genre, or external telemetry.
 */
object BhavishyaPreferencePolicy {
    fun <T> rank(
        candidates: List<BhavishyaCandidate<T>>,
        signals: List<BhavishyaSignal>,
        enabled: Boolean
    ): List<T> {
        if (!enabled || candidates.size < 2 || signals.isEmpty()) return candidates.map { it.value }

        val validSignals = signals.filter { it.contentId.isNotBlank() }
        val creatorAffinity = validSignals
            .filter { !it.creatorId.isNullOrBlank() }
            .groupBy { it.domain to it.creatorId }
            .mapValues { (_, entries) -> entries.map { it.feedback.weight }.average() }

        return candidates.mapIndexed { index, candidate ->
            val sameDomain = validSignals.filter { it.domain == candidate.domain }
            val direct = sameDomain.firstOrNull { it.contentId == candidate.contentId }
                ?.feedback?.weight?.times(6.0) ?: 0.0
            val creator = candidate.creatorId?.let { creatorAffinity[candidate.domain to it] }
                ?.times(2.0) ?: 0.0
            Triple(candidate.value, direct + creator, index)
        }.sortedWith(
            compareByDescending<Triple<T, Double, Int>> { it.second }.thenBy { it.third }
        ).map { it.first }
    }
}
