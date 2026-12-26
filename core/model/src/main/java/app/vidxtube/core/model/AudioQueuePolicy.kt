package app.vidxtube.core.model

/**
 * Pure queue navigation rules shared by the Swarlyx UI and playback lifecycle.
 * Shuffle order is explicit so callers can persist and restore it deterministically.
 */
object AudioQueuePolicy {
    /** Returns a reordered copy; invalid or no-op moves leave the queue unchanged. */
    fun <T> move(items: List<T>, fromIndex: Int, toIndex: Int): List<T> {
        if (fromIndex !in items.indices || toIndex !in items.indices || fromIndex == toIndex) return items
        return items.toMutableList().apply {
            add(toIndex, removeAt(fromIndex))
        }
    }

    fun shouldRepeatCurrent(queueSize: Int, repeatMode: AudioRepeatMode): Boolean =
        queueSize > 0 && (repeatMode == AudioRepeatMode.ONE ||
            (repeatMode == AudioRepeatMode.ALL && queueSize == 1))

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


    /** Selects the next not-yet-failed queue entry without looping forever on a broken queue. */
    fun nextAfterFailure(
        queueSize: Int,
        failedIndex: Int,
        repeatMode: AudioRepeatMode,
        shuffleOrder: List<Int>? = null,
        attemptedIndices: Set<Int> = emptySet()
    ): Int? {
        if (queueSize <= 0 || failedIndex !in 0 until queueSize) return null
        val order = shuffleOrder?.takeIf { candidate ->
            candidate.size == queueSize && candidate.toSet() == (0 until queueSize).toSet()
        } ?: (0 until queueSize).toList()
        val position = order.indexOf(failedIndex)
        if (position < 0) return null
        val candidates = buildList {
            addAll(order.drop(position + 1))
            if (repeatMode == AudioRepeatMode.ALL) addAll(order.take(position))
        }
        return candidates.firstOrNull { it != failedIndex && it !in attemptedIndices }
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
