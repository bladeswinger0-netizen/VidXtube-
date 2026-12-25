package app.vidxtube.core.network

/**
 * Selects the strongest identity-matched lyrics result without inventing
 * timestamps. Input order is the stable tie-breaker for equal-quality sources.
 */
internal object LyricsSelectionPolicy {
    fun best(vararg candidates: LyricsDocument?): LyricsDocument? =
        candidates.filterNotNull().maxWithOrNull(
            compareBy<LyricsDocument> { quality(it) }.thenByDescending { -candidates.indexOf(it) }
        )

    private fun quality(document: LyricsDocument): Int = when {
        document.isSynced && document.lines.any { it.words.isNotEmpty() } -> 2
        document.isSynced && document.lines.any { it.timestampMs != null } -> 1
        else -> 0
    }
}
