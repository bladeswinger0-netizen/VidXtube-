package app.vidxtube.core.player

/**
 * Sanitises the small, durable recipe used to re-resolve playback after process recovery.
 * Expiring stream URLs and request headers must never be written to this checkpoint.
 */
object PlaybackCheckpointPolicy {
    private val canonicalYouTubeId = Regex("^[A-Za-z0-9_-]{11}$")

    fun canonicalMediaId(value: String?): String? {
        val candidate = value?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return candidate.takeIf(canonicalYouTubeId::matches)
    }

    fun positionMs(value: Long): Long = value.coerceAtLeast(0L)
}
