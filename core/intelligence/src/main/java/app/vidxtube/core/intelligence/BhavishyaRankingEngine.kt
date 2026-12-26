package app.vidxtube.core.intelligence

import java.util.Locale
import kotlin.math.max
import kotlin.math.min

/** The two ranking surfaces share taste signals but never share candidate pools or queues. */
enum class BhavishyaSurface { VIDEO, MUSIC }

/**
 * An explicit, device-local preference snapshot.
 *
 * This type contains aggregates only: callers decide which user-approved signals
 * contribute to it. The engine does not read history, observe playback, persist
 * events, make network calls, infer mood, or collect telemetry.
 */
data class BhavishyaPreferenceProfile(
    val personalizationEnabled: Boolean = false,
    val sharedTagAffinity: Map<String, Double> = emptyMap(),
    val videoCreatorAffinity: Map<String, Double> = emptyMap(),
    val musicArtistAffinity: Map<String, Double> = emptyMap(),
    val recentlySeenVideoIds: Set<String> = emptySet(),
    val recentlyPlayedMusicIds: Set<String> = emptySet(),
    val avoidedVideoIds: Set<String> = emptySet(),
    val avoidedMusicIds: Set<String> = emptySet()
)

/** A source-ranked candidate supplied by VidxLY or Swarlyx; never fetched here. */
data class BhavishyaCandidate(
    val id: String,
    val surface: BhavishyaSurface,
    val tags: List<String> = emptyList(),
    val creatorOrArtistId: String? = null,
    val sourceScore: Double = 0.0
)

enum class BhavishyaRankingReason {
    SOURCE_RELEVANCE,
    SHARED_INTEREST,
    CREATOR_OR_ARTIST_PREFERENCE,
    RECENTLY_SEEN_PENALTY
}

data class BhavishyaRankedCandidate(
    val candidate: BhavishyaCandidate,
    val score: Double,
    val reasons: List<BhavishyaRankingReason>
)

/**
 * Deterministic, explainable, bounded local ranking shared by both experiences.
 *
 * It only reorders candidates already supplied by the owning experience. It
 * rejects cross-surface items and never creates content or queue entries.
 */
object BhavishyaRankingEngine {
    private const val SOURCE_WEIGHT = 0.40
    private const val TAG_WEIGHT = 0.35
    private const val CREATOR_WEIGHT = 0.25
    private const val RECENT_PENALTY = 0.20

    fun rank(
        profile: BhavishyaPreferenceProfile,
        candidates: List<BhavishyaCandidate>,
        surface: BhavishyaSurface
    ): List<BhavishyaRankedCandidate> {
        val recent = when (surface) {
            BhavishyaSurface.VIDEO -> profile.recentlySeenVideoIds
            BhavishyaSurface.MUSIC -> profile.recentlyPlayedMusicIds
        }.mapTo(HashSet(), ::normalise)

        val avoided = when (surface) {
            BhavishyaSurface.VIDEO -> profile.avoidedVideoIds
            BhavishyaSurface.MUSIC -> profile.avoidedMusicIds
        }.mapTo(HashSet(), ::normalise)

        val creatorAffinity = when (surface) {
            BhavishyaSurface.VIDEO -> profile.videoCreatorAffinity
            BhavishyaSurface.MUSIC -> profile.musicArtistAffinity
        }.normalisedWeights()

        val sharedAffinity = profile.sharedTagAffinity.normalisedWeights()

        return candidates.withIndex()
            .filter { (_, candidate) ->
                candidate.surface == surface &&
                    normalise(candidate.id).isNotEmpty() &&
                    normalise(candidate.id) !in avoided
            }
            .map { (index, candidate) ->
                val source = finiteUnit(candidate.sourceScore)
                if (!profile.personalizationEnabled) {
                    return@map IndexedRank(index, candidate, source, listOf(BhavishyaRankingReason.SOURCE_RELEVANCE))
                }

                val tagScore = candidate.tags.asSequence()
                    .mapNotNull { sharedAffinity[normalise(it)] }
                    .maxOrNull() ?: 0.0
                val creatorScore = candidate.creatorOrArtistId
                    ?.let { creatorAffinity[normalise(it)] } ?: 0.0
                val isRecent = normalise(candidate.id) in recent
                val score = (source * SOURCE_WEIGHT +
                    tagScore * TAG_WEIGHT +
                    creatorScore * CREATOR_WEIGHT -
                    if (isRecent) RECENT_PENALTY else 0.0).coerceIn(-1.0, 1.0)

                val reasons = buildList {
                    add(BhavishyaRankingReason.SOURCE_RELEVANCE)
                    if (tagScore > 0.0) add(BhavishyaRankingReason.SHARED_INTEREST)
                    if (creatorScore > 0.0) add(BhavishyaRankingReason.CREATOR_OR_ARTIST_PREFERENCE)
                    if (isRecent) add(BhavishyaRankingReason.RECENTLY_SEEN_PENALTY)
                }
                IndexedRank(index, candidate, score, reasons)
            }
            .sortedWith(compareByDescending<IndexedRank> { it.score }.thenBy { it.index })
            .map { BhavishyaRankedCandidate(it.candidate, it.score, it.reasons) }
    }

    private data class IndexedRank(
        val index: Int,
        val candidate: BhavishyaCandidate,
        val score: Double,
        val reasons: List<BhavishyaRankingReason>
    )

    private fun Map<String, Double>.normalisedWeights(): Map<String, Double> =
        entries.mapNotNull { (key, value) ->
            val id = normalise(key)
            if (id.isEmpty() || !value.isFinite()) null else id to value.coerceIn(0.0, 1.0)
        }.toMap()

    private fun normalise(value: String): String = value.trim().lowercase(Locale.ROOT)

    private fun finiteUnit(value: Double): Double =
        if (value.isFinite()) value.coerceIn(-1.0, 1.0) else 0.0
}
