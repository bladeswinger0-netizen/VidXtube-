package app.vidxtube.core.player

/**
 * Sanitizes and merges community-provided skip intervals before the service ticker
 * evaluates them. Intervals are returned in milliseconds, sorted and non-overlapping.
 */
object SponsorSkipPolicy {
    fun normalize(seconds: Iterable<Pair<Double, Double>>): List<Pair<Long, Long>> {
        val valid = seconds.mapNotNull { (start, end) ->
            if (!start.isFinite() || !end.isFinite() || start < 0.0 || end <= start) return@mapNotNull null
            val startMs = (start * 1_000.0).takeIf { it.isFinite() && it <= Long.MAX_VALUE.toDouble() }
                ?.toLong() ?: return@mapNotNull null
            val endMs = (end * 1_000.0).takeIf { it.isFinite() && it <= Long.MAX_VALUE.toDouble() }
                ?.toLong() ?: return@mapNotNull null
            (startMs to endMs).takeIf { it.second > it.first }
        }.sortedBy { it.first }
        if (valid.isEmpty()) return emptyList()
        val merged = mutableListOf<Pair<Long, Long>>()
        valid.forEach { interval ->
            val previous = merged.lastOrNull()
            if (previous != null && interval.first <= previous.second) {
                merged[merged.lastIndex] = previous.first to maxOf(previous.second, interval.second)
            } else merged += interval
        }
        return merged
    }

    /**
     * Finds one unskipped interval containing the current position.
     * This intentionally also handles a manual seek into a marked interval.
     */
    fun nextSkipTarget(
        positionMs: Long,
        intervals: List<Pair<Long, Long>>,
        skippedIndices: Set<Int>
    ): Pair<Int, Long>? {
        if (positionMs < 0L) return null
        val index = intervals.indexOfFirst { (start, end) ->
            positionMs >= start && positionMs < end
        }
        if (index < 0 || index in skippedIndices) return null
        return index to intervals[index].second
    }

    /** Re-arm a range only after playback has moved at least [rewindToleranceMs] before it. */
    fun rearmIndices(
        positionMs: Long,
        intervals: List<Pair<Long, Long>>,
        skippedIndices: Set<Int>,
        rewindToleranceMs: Long = 2_000L
    ): List<Int> {
        if (positionMs < 0L || rewindToleranceMs < 0L) return emptyList()
        return intervals.indices.filter { index ->
            index in skippedIndices && positionMs < intervals[index].first - rewindToleranceMs
        }
    }
}
