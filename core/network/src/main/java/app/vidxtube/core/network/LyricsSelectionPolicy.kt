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

    /**
     * Removes cues outside the actual media window. A final word that runs
     * past the track end is clipped; cues starting at/after the end are dropped.
     * Unknown duration leaves provider data untouched.
     */
    fun constrainToDuration(
        document: LyricsDocument?,
        durationMs: Long?
    ): LyricsDocument? {
        document ?: return null
        val boundedLines = if (durationMs == null || durationMs <= 0L) {
            document.lines
        } else {
            document.lines
                .filter { line -> line.timestampMs == null || line.timestampMs < durationMs }
                .map { line ->
                    line.copy(words = line.words
                        .filter { word -> word.startTimeMs < durationMs }
                        .map { word ->
                            if (word.endTimeMs > durationMs) word.copy(endTimeMs = durationMs)
                            else word
                        })
                }
        }
        if (boundedLines.isEmpty()) return null
        val safeLines = boundedLines.map { line ->
            if (line.words.isEmpty()) line
            else {
                val ordered = line.words.sortedBy { it.startTimeMs }
                if (hasValidWordTimeline(ordered)) line.copy(words = ordered)
                else line.copy(words = emptyList())
            }
        }
        if (safeLines == document.lines) return document
        return document.copy(
            lines = safeLines,
            isSynced = document.isSynced &&
                safeLines.any { it.timestampMs != null && it.timestampMs >= 0L }
        )
    }

    fun hasValidWordTiming(document: LyricsDocument): Boolean =
        document.isSynced && document.lines.any(::hasValidWordTimeline)

    private fun quality(document: LyricsDocument): Int = when {
        hasValidWordTiming(document) -> 2
        document.isSynced && document.lines.any { it.timestampMs != null && it.timestampMs >= 0L } -> 1
        else -> 0
    }

    private fun hasValidWordTimeline(line: LyricLine): Boolean =
        hasValidWordTimeline(line.words)

    private fun hasValidWordTimeline(words: List<LyricWord>): Boolean {
        if (words.isEmpty() || words.any {
                it.startTimeMs < 0L || it.endTimeMs <= it.startTimeMs || it.text.isBlank()
            }
        ) return false
        return words.zipWithNext().all { (current, next) ->
            current.startTimeMs < next.startTimeMs && current.endTimeMs <= next.startTimeMs
        }
    }
}
