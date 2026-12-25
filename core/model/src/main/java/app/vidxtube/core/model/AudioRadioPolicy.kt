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
        (existingQueue + seed).forEach { track ->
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
     * YouTube commonly exposes one artist as both "Artist" and "Artist - Topic"
     * or "Artist VEVO". Normalize those channel labels before diversity checks.
     */
    internal fun artistKey(value: String?): String? {
        var artist = value?.trim()?.lowercase() ?: return null
        artist = artist.replace(Regex("""\\s*[-–—]\\s*topic$"""), "")
            .replace(Regex("""\\s+vevo$"""), "")
            .replace(Regex("""\\s+official(?: artist channel)?$"""), "")
            .replace(Regex("""\\s+music$"""), "")
            .replace(Regex("""\\s+"""), " ")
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
            title = title.replace(Regex("""^$escaped\\s*[-–—:]\\s*"""), "")
                .replace(Regex("""\\s*[-–—:]\\s*$escaped$"""), "")
        }
        title = title.replace(Regex("""\\[[^]]*]""")) { match ->
            val label = match.value.lowercase()
            if (label.contains("official") || label.contains("audio") ||
                label.contains("lyrics") || label.contains("visualizer") ||
                label.contains("hd") || label.contains("4k")
            ) " " else match.value
        }
        title = title.replace(
            Regex("""\\b(official|audio|video|lyrics?|lyric video|visualizer|topic|hd|4k)\\b"""),
            " "
        )
        return title.replace(Regex("""[^\\p{L}\\p{N}]+"""), " ")
            .trim().replace(Regex("""\\s+"""), " ")
    }
}
