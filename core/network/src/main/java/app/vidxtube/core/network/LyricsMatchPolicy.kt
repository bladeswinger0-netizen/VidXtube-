package app.vidxtube.core.network

/**
 * Conservative identity gate for external lyric results.
 *
 * Lyrics are easy to misattribute when a title is common. A candidate must
 * match the normalized title, match the primary artist when supplied, and
 * remain within a bounded duration window when both durations are known.
 */
internal object LyricsMatchPolicy {
    fun accepts(
        requestedTitle: String,
        requestedArtist: String?,
        requestedDurationMs: Long?,
        candidateTitle: String,
        candidateArtist: String?,
        candidateDurationMs: Long?,
        durationToleranceMs: Long = 15_000L
    ): Boolean {
        if (normalizeTitle(requestedTitle).isBlank() ||
            normalizeTitle(requestedTitle) != normalizeTitle(candidateTitle)
        ) return false

        val expectedArtist = normalizeArtist(requestedArtist.orEmpty())
        val actualArtist = normalizeArtist(candidateArtist.orEmpty())
        if (expectedArtist.isNotBlank() &&
            (actualArtist.isBlank() || expectedArtist != actualArtist)
        ) return false

        if (requestedDurationMs != null && requestedDurationMs > 0L &&
            candidateDurationMs != null && candidateDurationMs > 0L &&
            kotlin.math.abs(candidateDurationMs - requestedDurationMs) > durationToleranceMs
        ) return false

        return true
    }

    private fun normalizeArtist(value: String): String {
        val cleaned = value.replace(Regex("""\s*-\s*(topic|vevo)$""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s+(feat\.?|ft\.?).*$""", RegexOption.IGNORE_CASE), "")
        return normalizeTitle(cleaned)
    }

    private fun normalizeTitle(value: String): String {
        val withoutBracketedPromotion = value
            .replace(
                Regex("""[\\[(](?:official(?:\\s+(?:music\\s+)?)?(?:audio|video)?|audio|lyrics|lyric\\s+video|music\\s+video|visualizer|hd|4k)[\\])]""", RegexOption.IGNORE_CASE),
                " "
            )
        val withoutTrailingPromotion = withoutBracketedPromotion.replace(
            Regex(
                """(?:\\s*[-|:]\\s*|\\s+)\\b(?:official(?:\\s+(?:music\\s+)?)?(?:audio|video)?|audio|lyrics|lyric\\s+video|music\\s+video|visualizer|hd|4k)\\b\\s*$""",
                RegexOption.IGNORE_CASE
            ),
            " "
        )
        return withoutTrailingPromotion.lowercase()
            .replace(Regex("""[^\\p{L}\\p{N}]+"""), " ")
            .trim()
            .replace(Regex("""\\s+"""), " ")
    }
}
