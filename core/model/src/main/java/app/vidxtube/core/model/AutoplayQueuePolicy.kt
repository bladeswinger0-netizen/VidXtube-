package app.vidxtube.core.model

/**
 * Resolves the next item from the exact ordered list currently being played.
 * A stale index is repaired by looking up the current video ID; the policy
 * never sorts or otherwise changes the caller's visible ordering.
 */
object AutoplayQueuePolicy {
    fun nextVideo(items: List<Video>, currentVideoId: String, currentIndex: Int): Video? {
        if (items.isEmpty() || currentVideoId.isBlank()) return null
        val resolvedIndex = if (items.getOrNull(currentIndex)?.id == currentVideoId) {
            currentIndex
        } else {
            items.indexOfFirst { it.id == currentVideoId }
        }
        if (resolvedIndex < 0) return null
        return items.getOrNull(resolvedIndex + 1)
    }
}
