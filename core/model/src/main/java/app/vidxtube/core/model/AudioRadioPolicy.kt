package app.vidxtube.core.model

/**
 * Removes duplicate recordings/alternate uploads from seed-radio candidates
 * and limits artist repetition so Up Next feels like discovery, not a channel
 * mirror. Candidate ordering from YouTube Music is retained.
 */
object AudioRadioPolicy {
    fun select(
        seed: AudioTrack,
        existingQueue: List<AudioTrack>,
        candidates: List<AudioTrack>,
        limit: Int = 30,
        maxTracksPerArtist: Int = 2
    ): List<AudioTrack> {
        if (limit <= 0) return emptyList()
        val seenIds = (existingQueue.map(AudioTrack::videoId) + seed.videoId).toMutableSet()
        val seenTitles = (existingQueue.map { normalizeTitle(it.title) } + normalizeTitle(seed.title))
            .filter(String::isNotBlank).toMutableSet()
        val artistCounts = mutableMapOf<String, Int>()
        (existingQueue + seed).forEach { track ->
            artistKey(track.artistName)?.let { artistCounts[it] = (artistCounts[it] ?: 0) + 1 }
        }
        val result = mutableListOf<AudioTrack>()
        candidates.forEach { candidate ->
            if (result.size >= limit) return@forEach
            if (!seenIds.add(candidate.videoId)) return@forEach
            val titleKey = normalizeTitle(candidate.title)
            if (titleKey.isBlank() || !seenTitles.add(titleKey)) return@forEach
            val artist = artistKey(candidate.artistName)
            if (artist != null) {
                val count = artistCounts[artist] ?: 0
                if (count >= maxTracksPerArtist.coerceAtLeast(1)) return@forEach
                artistCounts[artist] = count + 1
            }
            result += candidate
        }
        return result
    }

    private fun artistKey(value: String?): String? =
        value?.trim()?.lowercase()?.replace(Regex("\\s+"), " ")?.takeIf(String::isNotBlank)

    internal fun normalizeTitle(value: String): String {
        var title = value.lowercase()
        title = title.replace(Regex("\\[[^]]*]"), " ")
            .replace(Regex("\\([^)]*\\)"), " ")
        title = title.replace(
            Regex("\\b(official|audio|video|lyrics?|lyric video|visualizer|topic|hd|4k|remaster(ed)?|live|cover|karaoke|slowed|reverb|sped up|nightcore|remix|version)\\b"),
            " "
        )
        return title.replace(Regex("[^\\p{L}\\p{N}]+"), " ")
            .trim().replace(Regex("\\s+"), " ")
    }
}
