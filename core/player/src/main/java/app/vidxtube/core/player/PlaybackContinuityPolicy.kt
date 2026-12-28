package app.vidxtube.core.player

/**
 * Pure playback-continuity decisions shared by service recovery and regression tests.
 * It deliberately carries only the live playhead/intent and transient caption payload;
 * signed media URLs and request headers are never part of a recovery snapshot.
 */
object PlaybackContinuityPolicy {
    data class Snapshot(
        val positionMs: Long,
        val playWhenReady: Boolean
    )

    fun snapshot(positionMs: Long, playWhenReady: Boolean): Snapshot =
        Snapshot(positionMs = positionMs.coerceAtLeast(0L), playWhenReady = playWhenReady)

    fun isCurrentRecovery(
        requestGeneration: Long,
        currentGeneration: Long,
        requestedMediaId: String,
        currentMediaId: String?,
        playerIsActive: Boolean
    ): Boolean = playerIsActive &&
        requestGeneration == currentGeneration &&
        requestedMediaId.isNotBlank() &&
        requestedMediaId == currentMediaId

    /**
     * Prefer newly extracted captions when present; otherwise retain the previous
     * transient subtitle recipe so a temporary extractor omission does not silently
     * remove captions during stream recovery.
     */
    fun captionsForRecovery(refreshed: String?, existing: String?): String? =
        refreshed?.takeIf(String::isNotBlank) ?: existing?.takeIf(String::isNotBlank)
}
