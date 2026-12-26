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

        if (limit <= 0 || candidates.isEmpty()) return emptyList()

        val seenIds = (existingQueue.map(AudioTrack::videoId) + seed.videoId).toMutableSet()
        val seenTitles = (existingQueue.map { normalizeTitle(it.title, it.artistName) } +
            normalizeTitle(seed.title, seed.artistName))
            .filter(String::isNotBlank).toMutableSet()
        val artistCounts = mutableMapOf<String, Int>()
        (existingQueue + seed).distinctBy(AudioTrack::videoId).forEach { track ->
            artistKeys(track).forEach { key -> artistCounts[key] = (artistCounts[key] ?: 0) + 1 }
        }

        // Keep provider order within each artist while interleaving artist groups,
        // so one prolific artist cannot dominate the first part of Up Next.
        // Stable channel IDs group aliases; normalized names cross-check older entries.
        val groups = candidates.withIndex()
            .groupBy { (_, track) -> artistKey(track) ?: "track:${track.videoId}" }
            .values
            .map { indexed -> indexed.sortedBy { it.index } }
            .sortedWith(compareBy<List<IndexedValue<AudioTrack>>>(
                { group -> artistKeys(group.first().value).maxOfOrNull { artistCounts[it] ?: 0 } ?: 0 },
                { group -> group.first().index }
            ))

        val result = mutableListOf<AudioTrack>()
        var round = 0
        while (result.size < limit && groups.any { it.size > round }) {
            for (group in groups) {
                val candidate = group.getOrNull(round)?.value ?: continue
                if (result.size >= limit) break
                if (!seenIds.add(candidate.videoId)) continue

                val titleKey = normalizeTitle(candidate.title, candidate.artistName)
                if (titleKey.isBlank() || !seenTitles.add(titleKey)) continue

                val keys = artistKeys(candidate)
                if (keys.isNotEmpty()) {
                    val count = keys.maxOfOrNull { artistCounts[it] ?: 0 } ?: 0
                    if (count >= maxTracksPerArtist.coerceAtLeast(1)) continue
                    keys.forEach { key -> artistCounts[key] = (artistCounts[key] ?: 0) + 1 }
                }
                result += candidate
            }
            round++
        }
        return result
    }

    internal fun artistKey(track: AudioTrack): String? = artistKeys(track).firstOrNull()

    /** Keep both stable and display identities so entries without IDs still match. */
    private fun artistKeys(track: AudioTrack): List<String> = buildList {
        track.artistId?.trim()?.takeIf(String::isNotBlank)?.lowercase()?.let { add("id:$it") }
        artistKey(track.artistName)?.let { add("name:$it") }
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
        // Remove only presentation labels, not words that are part of a real
        // title. Global token removal made "Video Games" collide with "Games".
        val bracketedPresentationLabel = Regex(
            """\s*[\[(](?:official(?:\s+(?:audio|video|lyrics?))?|hd(?:\s+lyrics?)?|audio|video|lyrics?|lyric\s+video|visualizer|4k|topic)[\])]\s*$""",
            RegexOption.IGNORE_CASE
        )
        title = title.replace(bracketedPresentationLabel, "")
        val trailingPresentationLabel = Regex(
            """\s+(?:[-–—:]\s*)?(?:official(?:\s+(?:audio|video|lyrics?))?|hd(?:\s+lyrics?)?|audio|video|lyrics?|lyric\s+video|visualizer|4k|topic)$""",
            RegexOption.IGNORE_CASE
        )
        while (trailingPresentationLabel.containsMatchIn(title)) {
            title = title.replace(trailingPresentationLabel, "").trim()
        }
        return title.replace(Regex("""[^\p{L}\p{N}]+"""), " ")
            .trim().replace(Regex("""\s+"""), " ")
    }
}
