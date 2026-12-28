package app.vidxtube.core.model

/** User-visible ordering modes for the local subscriptions feed. */
enum class DiscoveryFeedMode {
    LATEST,
    UNWATCHED,
    CHANNEL_MIX
}

/**
 * Deterministic, device-local feed ordering. It never infers hidden interests,
 * uploads watch history, or labels public search results as personalized trends.
 */
object DiscoveryFeedPolicy {
    fun order(
        videos: List<Video>,
        watchedVideoIds: Set<String>,
        mode: DiscoveryFeedMode
    ): List<Video> {
        val unique = videos.asSequence()
            .filter { it.id.isNotBlank() }
            .distinctBy(Video::id)
            .toList()
        val latest = compareByDescending<Video> { it.publishedAtEpochMs ?: Long.MIN_VALUE }
            .thenBy { it.id }

        return when (mode) {
            DiscoveryFeedMode.LATEST -> unique.sortedWith(latest)
            DiscoveryFeedMode.UNWATCHED -> unique
                .filterNot { it.id in watchedVideoIds }
                .sortedWith(latest)
            DiscoveryFeedMode.CHANNEL_MIX -> interleaveChannels(unique)
        }
    }

    /**
     * Round-robins newest-first channel buckets. Unknown channel identity gets
     * a per-video bucket so unrelated unknown creators are never merged.
     */
    private fun interleaveChannels(videos: List<Video>): List<Video> {
        val buckets = videos.groupBy { video ->
            video.channelId?.takeIf(String::isNotBlank)
                ?: video.channelName?.takeIf(String::isNotBlank)?.let { "name:$it" }
                ?: "video:${video.id}"
        }.values.map { bucket ->
            bucket.sortedWith(
                compareByDescending<Video> { it.publishedAtEpochMs ?: Long.MIN_VALUE }
                    .thenBy { it.id }
            )
        }.sortedWith(
            compareByDescending<List<Video>> { it.firstOrNull()?.publishedAtEpochMs ?: Long.MIN_VALUE }
                .thenBy { it.firstOrNull()?.id.orEmpty() }
        )

        val result = ArrayList<Video>(videos.size)
        var index = 0
        while (result.size < videos.size) {
            var added = false
            buckets.forEach { bucket ->
                bucket.getOrNull(index)?.let {
                    result += it
                    added = true
                }
            }
            if (!added) break
            index += 1
        }
        return result
    }
}
