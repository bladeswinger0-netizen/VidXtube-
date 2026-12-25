package app.vidxtube.core.model

/**
 * Describes the only media-source change that a personality transformation may require.
 * Entering Swarlyx keeps the current item; leaving an audio-only stream resolves a video
 * rendition at the captured playhead and restores the user's play/pause intent.
 */
data class ExperienceHandoff(
    val resolveVideoRendition: Boolean,
    val resumePositionMs: Long,
    val playWhenReady: Boolean
)

object ExperienceHandoffPolicy {
    fun decide(
        enteringMusic: Boolean,
        currentStreamIsAudioOnly: Boolean,
        currentPositionMs: Long,
        playWhenReady: Boolean
    ): ExperienceHandoff = ExperienceHandoff(
        resolveVideoRendition = if (enteringMusic) false else currentStreamIsAudioOnly,
        resumePositionMs = currentPositionMs.coerceAtLeast(0L),
        playWhenReady = playWhenReady
    )
}
