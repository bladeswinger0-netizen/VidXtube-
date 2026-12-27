package app.vidxtube.core.model

/** Selects only genuine audio-only resources for Swarlyx playback and bounded retries. */
object AudioStreamSelector {
    fun bestIndex(streams: List<StreamVariant>): Int =
        streams.indices
            .filter { index -> streams[index].isAudioOnly && streams[index].url.isNotBlank() }
            .maxByOrNull { index -> streams[index].bitrate ?: 0L }
            ?: -1

    /** Rebinds a previous audio quality to a refreshed list whose ordering may change. */
    fun selectIndex(streams: List<StreamVariant>, preferredBitrate: Long?): Int {
        val candidates = streams.indices.filter { streams[it].isAudioOnly && streams[it].url.isNotBlank() }
        if (candidates.isEmpty()) return -1
        if (preferredBitrate == null || preferredBitrate <= 0L) {
            return candidates.maxByOrNull { streams[it].bitrate ?: 0L } ?: -1
        }
        return candidates.filter { (streams[it].bitrate ?: 0L) <= preferredBitrate }
            .maxByOrNull { streams[it].bitrate ?: 0L }
            ?: candidates.minByOrNull { kotlin.math.abs((streams[it].bitrate ?: 0L) - preferredBitrate) }
            ?: -1
    }

    /** Prefer the nearest lower bitrate; if none exists, try the best remaining audio rendition. */
    fun fallbackIndex(streams: List<StreamVariant>, currentIndex: Int): Int? {
        if (currentIndex !in streams.indices || !streams[currentIndex].isAudioOnly) return null
        val candidates = streams.indices.filter { index ->
            index != currentIndex && streams[index].isAudioOnly && streams[index].url.isNotBlank()
        }
        if (candidates.isEmpty()) return null
        val currentBitrate = streams[currentIndex].bitrate ?: Long.MAX_VALUE
        return candidates
            .filter { index -> (streams[index].bitrate ?: 0L) < currentBitrate }
            .maxByOrNull { index -> streams[index].bitrate ?: 0L }
            ?: candidates.maxByOrNull { index -> streams[index].bitrate ?: 0L }
    }
}
