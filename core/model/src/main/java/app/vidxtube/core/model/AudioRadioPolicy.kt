package app.vidxtube.core.model

/**
 * Cleans YouTube Music seed-radio candidates without confusing channel aliases
 * with different artists or collapsing distinct versions into the same song.
 *
 * The extractor's radio order is the relevance signal: this policy only
 * removes likely duplicate uploads and limits repeated artists. It does not
 * pretend to infer genre or taste from metadata that YouTube does not expose.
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
        val seenTitles = (existingQueue.map { normalizeTitle(it.title, it.artistName) } +
            normalizeTitle(seed.title, seed.artistName))
            .filter(String::isNotBlank).toMutableSet()
        val artistCounts = mutableMapOf<String, Int>()
        (existingQueue + seed).distinctBy(AudioTrack::videoId).forEach { track ->
            artistKey(track.artistName)?.let { artistCounts[it] = (artistCounts[it] ?: 0) + 1 }
        }

        val result = mutableListOf<AudioTrack>()
        for (candidate in candidates) {
            if (result.size >= limit) break
            if (!seenIds.add(candidate.videoId)) continue

            val titleKey = normalizeTitle(candidate.title, candidate.artistName)
            if (titleKey.isBlank() || !seenTitles.add(titleKey)) continue

            val artist = artistKey(candidate.artistName)
            if (artist != null) {
                val count = artistCounts[artist] ?: 0
                if (count >= maxTracksPerArtist.coerceAtLeast(1)) continue
                artistCounts[artist] = count + 1
            }
            result += candidate
        }
        return result
    }

    /**
     * Places newly discovered radio recommendations immediately after the active
     * seed. Existing upcoming tracks remain queued after the recommendations,
     * so the visible Up Next order and every playback advance use one sequence.
     */
    fun insertAfterSeed(
        seed: AudioTrack,
        existingQueue: List<AudioTrack>,
        recommendations: List<AudioTrack>
    ): List<AudioTrack> {
        val queue = existingQueue.distinctBy(AudioTrack::videoId)
        val seedIndex = queue.indexOfFirst { it.videoId == seed.videoId }
        val prefix = if (seedIndex >= 0) queue.take(seedIndex + 1) else listOf(seed)
        val suffix = if (seedIndex >= 0) queue.drop(seedIndex + 1)
            else queue.filterNot { it.videoId == seed.videoId }
        val prefixIds = prefix.map(AudioTrack::videoId).toSet()
        val additions = recommendations.distinctBy(AudioTrack::videoId)
            .filterNot { it.videoId in prefixIds }
        val additionIds = additions.map(AudioTrack::videoId).toSet()
        return (prefix + additions + suffix.filterNot { it.videoId in additionIds })
            .distinctBy(AudioTrack::videoId)
    }

    /** Normalize YouTube aliases such as "Artist - Topic" and "Artist VEVO". */
    internal fun artistKey(value: String?): String? {
        var artist = value?.trim()?.lowercase() ?: return null
        artist = artist.replace(Regex("""\s*[-–—]\s*topic$"""), "")
            .replace(Regex("""\s+vevo$"""), "")
            .replace(Regex("""\s+official(?: artist channel)?$"""), "")
            .replace(Regex("""\s+music$"""), "")
            .replace(Regex("""\s+"""), " ")
            .trim()
        return artist.takeIf(String::isNotBlank)
    }

    /**
     * Strip upload/presentation labels and artist-name wrappers, but preserve
     * meaningful variants such as Live, Remix, Cover, Karaoke and Slowed.
     */
    internal fun normalizeTitle(value: String, artistName: String? = null): String {
        var title = value.lowercase().trim()
        val artist = artistKey(artistName)
        if (!artist.isNullOrBlank()) {
            val escaped = Regex.escape(artist)
            title = title.replace(Regex("""^$escaped\s*[-–—:]\s*"""), "")
                .replace(Regex("""\s*[-–—:]\s*$escaped$"""), "")
        }
        title = title.replace(Regex("""\[[^]]*]""")) { match ->
            val label = match.value.lowercase()
            if (label.contains("official") || label.contains("audio") ||
                label.contains("lyrics") || label.contains("visualizer") ||
                label.contains("hd") || label.contains("4k")
            ) " " else match.value
        }
        title = title.replace(
            Regex("""\b(official|audio|video|lyrics?|lyric video|visualizer|topic|hd|4k)\b"""),
            " "
        )
        return title.replace(Regex("""[^\p{L}\p{N}]+"""), " ")
            .trim().replace(Regex("""\s+"""), " ")
    }
}
