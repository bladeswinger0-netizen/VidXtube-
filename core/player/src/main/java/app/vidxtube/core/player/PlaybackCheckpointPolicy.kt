package app.vidxtube.core.player

/**
 * Durable playback checkpoints contain stable YouTube identity and user intent only.
 * Stream URLs, request headers and caption endpoints are deliberately not represented.
 */
object PlaybackCheckpointPolicy {
    private val youtubeId = Regex("^[A-Za-z0-9_-]{11}$")

    fun canonicalMediaId(value: String?): String? =
        value?.trim()?.takeIf(youtubeId::matches)

    fun positionMs(value: Long): Long = value.coerceAtLeast(0L)
}
