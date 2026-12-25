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

    private fun quality(document: LyricsDocument): Int = when {
        document.isSynced && document.lines.any { it.words.isNotEmpty() } -> 2
        document.isSynced && document.lines.any { it.timestampMs != null } -> 1
        else -> 0
    }
}
