package app.vidxtube.core.player

/**
 * Playback-speed policy for the VidxLY press-and-hold cinema warp gesture.
 * The hold speed is transient; release restores the exact prior user speed
 * after bounding it to Media3's supported practical range.
 */
object CinemaGesturePolicy {
    const val HOLD_WARP_SPEED = 2f

    fun restoreSpeed(previousSpeed: Float): Float =
        if (previousSpeed.isFinite()) previousSpeed.coerceIn(0.25f, 4f) else 1f

    /** Normalized vertical gesture level: upward increases, downward decreases. */
    fun adjustLevel(startLevel: Float, deltaY: Float, surfaceHeight: Float): Float {
        if (!startLevel.isFinite() || !deltaY.isFinite() || !surfaceHeight.isFinite() || surfaceHeight <= 0f) return 0f
        return (startLevel - deltaY / surfaceHeight).coerceIn(0f, 1f)
    }

    /** Returns a clipped normalized SponsorBlock range, or null for invalid/irrelevant data. */
    fun timelineRange(startSeconds: Double, endSeconds: Double, durationMs: Long): Pair<Float, Float>? {
        if (durationMs <= 0L || !startSeconds.isFinite() || !endSeconds.isFinite()) return null
        if (startSeconds < 0.0 || endSeconds <= startSeconds) return null
        val durationSeconds = durationMs / 1000.0
        if (startSeconds >= durationSeconds) return null
        val clippedEnd = endSeconds.coerceAtMost(durationSeconds)
        if (clippedEnd <= startSeconds) return null
        return (startSeconds / durationSeconds).toFloat().coerceIn(0f, 1f) to
            (clippedEnd / durationSeconds).toFloat().coerceIn(0f, 1f)
    }
    /** Normalized chapter start for a seek-timeline marker. */
    fun chapterPosition(startSeconds: Int, durationMs: Long): Float? {
        if (durationMs <= 0L || startSeconds < 0) return null
        val durationSeconds = durationMs / 1000.0
        if (startSeconds.toDouble() >= durationSeconds) return null
        return (startSeconds / durationSeconds).toFloat().coerceIn(0f, 1f)
    }
}
