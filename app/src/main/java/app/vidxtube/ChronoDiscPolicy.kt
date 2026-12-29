package app.vidxtube

/** Pure, bounded angle-to-playhead mapping for the Swarlyx 360-degree scrub ring. */
internal object ChronoDiscPolicy {
    fun targetMs(angleDegrees: Float, durationMs: Long): Long? {
        if (durationMs <= 0L || !angleDegrees.isFinite()) return null
        val normalized = ((angleDegrees % 360f) + 360f) % 360f
        return (durationMs.toDouble() * normalized.toDouble() / 360.0)
            .toLong().coerceIn(0L, durationMs)
    }

    fun progress(positionMs: Long, durationMs: Long): Float =
        if (durationMs <= 0L) 0f else
            (positionMs.coerceIn(0L, durationMs).toDouble() / durationMs.toDouble()).toFloat()
}
