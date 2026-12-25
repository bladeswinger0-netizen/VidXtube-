package app.vidxtube.core.model

import java.util.Locale
import kotlin.math.abs

/**
 * Verifies that an audio catalogue item and its freshly extracted playback
 * metadata describe the same recording before Swarlyx accepts its stream.
 *
 * Missing optional metadata is tolerated; contradictory metadata is not.
 * Stream URLs are deliberately outside this policy.
 */
data class AudioTrackMatchResult(
    val accepted: Boolean,
    val reason: String? = null,
    val durationDifferenceSeconds: Long? = null
)

object AudioTrackMatchPolicy {
    const val DEFAULT_DURATION_TOLERANCE_SECONDS = 5L

    fun evaluate(
        requested: Video,
        resolved: Video,
        durationToleranceSeconds: Long = DEFAULT_DURATION_TOLERANCE_SECONDS
    ): AudioTrackMatchResult {
        if (requested.id.isNotBlank() && resolved.id.isNotBlank() && requested.id != resolved.id) {
            return AudioTrackMatchResult(false, "The resolved YouTube ID does not match the selected track.")
        }

        val requestedTitle = normalizeTitle(requested.title)
        val resolvedTitle = normalizeTitle(resolved.title)
        if (requestedTitle.isNotEmpty() && resolvedTitle.isNotEmpty() && requestedTitle != resolvedTitle) {
            return AudioTrackMatchResult(false, "The resolved title does not match the selected track.")
        }

        val requestedArtist = normalizeArtist(requested.channelName)
        val resolvedArtist = normalizeArtist(resolved.channelName)
        if (requestedArtist.isNotEmpty() && resolvedArtist.isNotEmpty() &&
            requestedArtist != resolvedArtist
        ) {
            return AudioTrackMatchResult(false, "The resolved artist does not match the selected track.")
        }

        val requestedDuration = requested.durationSeconds?.takeIf { it > 0L }
        val resolvedDuration = resolved.durationSeconds?.takeIf { it > 0L }
        val difference = if (requestedDuration != null && resolvedDuration != null) {
            abs(requestedDuration - resolvedDuration)
        } else null
        val tolerance = durationToleranceSeconds.coerceAtLeast(0L)
        if (difference != null && difference > tolerance) {
            return AudioTrackMatchResult(
                false,
                "The resolved recording duration differs from the selected track by more than $tolerance seconds.",
                difference
            )
        }

        return AudioTrackMatchResult(true, durationDifferenceSeconds = difference)
    }

    private fun normalizeTitle(value: String): String {
        var normalized = value.lowercase(Locale.ROOT).trim()
        val removableSuffix = Regex(
            """\s*[\[(](?:official\s+)?(?:audio|video|lyrics?|visualizer|lyric\s+video)[\])]\s*$"""
        )
        while (removableSuffix.containsMatchIn(normalized)) {
            normalized = normalized.replace(removableSuffix, "").trim()
        }
        return normalized.replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim().replace(Regex("\\s+"), " ")
    }

    private fun normalizeArtist(value: String?): String {
        if (value.isNullOrBlank()) return ""
        return value.lowercase(Locale.ROOT)
            .replace(Regex("""\s*[-–—]\s*topic\s*$"""), "")
            .replace(Regex("""\s*vevo\s*$"""), "")
            .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
            .trim()
            .replace(Regex("\\s+"), " ")
    }
}
