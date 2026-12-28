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
}
