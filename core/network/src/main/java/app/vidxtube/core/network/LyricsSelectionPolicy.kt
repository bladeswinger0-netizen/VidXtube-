package app.vidxtube.core.network

/**
 * Selects the strongest identity-matched lyrics result without inventing
 * timestamps. Input order is the stable tie-breaker for equal-quality sources.
 */
internal object LyricsSelectionPolicy {
    fun best(vararg candidates: LyricsDocument?): LyricsDocument? =
        candidates.asList().filterNotNull().withIndex().maxWithOrNull(
            compareBy<IndexedValue<LyricsDocument>> { quality(it.value) }
                .thenBy { -it.index }
        )?.value

    fun hasValidWordTiming(document: LyricsDocument): Boolean =
        document.isSynced && document.lines.any(::hasValidWordTimeline)

    private fun quality(document: LyricsDocument): Int = when {
        hasValidWordTiming(document) -> 2
        document.isSynced && document.lines.any { it.timestampMs != null && it.timestampMs >= 0L } -> 1
        else -> 0
    }

    private fun hasValidWordTimeline(line: LyricLine): Boolean {
        val words = line.words
        if (words.isEmpty() || words.any {
                it.startTimeMs < 0L || it.endTimeMs <= it.startTimeMs || it.text.isBlank()
            }
        ) return false
        val ordered = words.sortedBy { it.startTimeMs }
        return ordered.zipWithNext().all { (current, next) ->
            current.startTimeMs < next.startTimeMs && current.endTimeMs <= next.startTimeMs
        }
    }
}
