package app.vidxtube

/** Pure gesture mapping shared by the Horizon Capsule mini-player. */
internal object HorizonCapsuleGesturePolicy {
    fun shouldExpand(verticalDistancePx: Float): Boolean =
        verticalDistancePx.isFinite() && verticalDistancePx < -24f

    fun seekTarget(positionMs: Long, durationMs: Long, horizontalDistancePx: Float, widthPx: Float): Long? {
        if (durationMs <= 0L || !horizontalDistancePx.isFinite() || !widthPx.isFinite() || widthPx <= 0f) return null
        if (kotlin.math.abs(horizontalDistancePx) <= 8f) return null
        val delta = (horizontalDistancePx.toDouble() / widthPx.toDouble() * durationMs.toDouble() * 0.32)
            .toLong()
        return (positionMs + delta).coerceIn(0L, durationMs)
    }
}
