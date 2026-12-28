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

    /** 1 = left-side brightness, 2 = right-side volume, 0 = not a vertical gesture. */
    fun verticalGestureMode(
        startX: Float,
        deltaX: Float,
        deltaY: Float,
        surfaceWidth: Float,
        touchSlop: Float
    ): Int {
        if (!startX.isFinite() || !deltaX.isFinite() || !deltaY.isFinite() ||
            !surfaceWidth.isFinite() || !touchSlop.isFinite() ||
            surfaceWidth <= 0f || touchSlop < 0f || startX !in 0f..surfaceWidth
        ) return 0
        if (kotlin.math.abs(deltaY) <= touchSlop * 1.5f ||
            kotlin.math.abs(deltaY) <= kotlin.math.abs(deltaX) * 1.2f
        ) return 0
        return if (startX < surfaceWidth / 2f) 1 else 2
    }

    /** Safe chapter seek target; invalid and out-of-duration chapter metadata is ignored. */
    fun chapterSeekTargetMs(startSeconds: Int, durationMs: Long): Long? {
        if (durationMs <= 0L || startSeconds < 0) return null
        val target = startSeconds.toLong() * 1_000L
        return target.takeIf { it < durationMs }
    }

    /** Start time of the chapter containing the current playback position. */
    fun activeChapterStart(
        chapterStartsSeconds: List<Int>,
        positionMs: Long,
        durationMs: Long
    ): Int? {
        if (durationMs <= 0L || positionMs < 0L) return null
        val position = positionMs.coerceAtMost(durationMs - 1L)
        return chapterStartsSeconds.asSequence()
            .filter { chapterSeekTargetMs(it, durationMs) != null && it.toLong() * 1_000L <= position }
            .distinct()
            .maxOrNull()
    }

    /** Normalized chapter start for a seek-timeline marker. */
    fun chapterPosition(startSeconds: Int, durationMs: Long): Float? {
        if (durationMs <= 0L || startSeconds < 0) return null
        val durationSeconds = durationMs / 1000.0
        if (startSeconds.toDouble() >= durationSeconds) return null
        return (startSeconds / durationSeconds).toFloat().coerceIn(0f, 1f)
    }
}
