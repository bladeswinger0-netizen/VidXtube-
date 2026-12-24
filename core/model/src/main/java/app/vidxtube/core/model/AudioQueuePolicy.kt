package app.vidxtube.core.model

/**
 * Pure queue navigation rules shared by the Swarlyx UI and playback lifecycle.
 * Shuffle order is explicit so callers can persist and restore it deterministically.
 */
object AudioQueuePolicy {
    fun nextIndex(
        queueSize: Int,
        currentIndex: Int,
        repeatMode: AudioRepeatMode,
        shuffleOrder: List<Int>? = null
    ): Int? {
        if (queueSize <= 0 || currentIndex !in 0 until queueSize) return null
        if (repeatMode == AudioRepeatMode.ONE) return currentIndex

        val order = shuffleOrder?.takeIf { candidate ->
            candidate.size == queueSize &&
                candidate.toSet() == (0 until queueSize).toSet() &&
                candidate.indexOf(currentIndex) >= 0
        } ?: (0 until queueSize).toList()

        val position = order.indexOf(currentIndex)
        if (position < order.lastIndex) return order[position + 1]
        return if (repeatMode == AudioRepeatMode.ALL) order.first() else null
    }

    fun previousIndex(
        queueSize: Int,
        currentIndex: Int,
        currentPositionMs: Long,
        restartThresholdMs: Long = 3_000L,
        shuffleOrder: List<Int>? = null
    ): Int? {
        if (queueSize <= 0 || currentIndex !in 0 until queueSize) return null
        if (currentPositionMs > restartThresholdMs.coerceAtLeast(0L)) return currentIndex

        val order = shuffleOrder?.takeIf { candidate ->
            candidate.size == queueSize &&
                candidate.toSet() == (0 until queueSize).toSet()
        } ?: (0 until queueSize).toList()
        val position = order.indexOf(currentIndex)
        return order.getOrNull(position - 1)
    }
}
