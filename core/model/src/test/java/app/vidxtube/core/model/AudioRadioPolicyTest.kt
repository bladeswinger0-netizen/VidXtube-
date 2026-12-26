package app.vidxtube.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class AudioRadioPolicyTest {
    private fun track(id: String, title: String, artist: String) =
        AudioTrack(id, title, artist, null, null, 180_000L, "https://www.youtube.com/watch?v=$id")

    @Test fun removesSeedAndSameSongAcrossTopicAndOfficialChannels() {
        val seed = track("seed0000001", "Midnight City", "M83")
        val candidates = listOf(
            track("copy0000001", "M83 - Midnight City (Official Audio)", "M83 - Topic"),
            track("copy0000002", "Midnight City [HD Lyrics]", "M83 VEVO"),
            track("fresh000001", "Intro", "The xx")
        )
        assertEquals(
            listOf("fresh000001"),
            AudioRadioPolicy.select(seed, emptyList(), candidates).map { it.videoId }
        )
    }

    @Test fun removesDuplicateVideoIdsAndExistingQueueItems() {
        val seed = track("seed0000001", "Seed Song", "Seed Artist")
        val existing = listOf(track("queued00001", "Already Queued", "Artist A"))
        val candidates = listOf(
            existing.single(),
            track("queued00001", "Different Metadata", "Artist B"),
            track("fresh000001", "Fresh Song", "Artist B")
        )
        assertEquals(
            listOf("fresh000001"),
            AudioRadioPolicy.select(seed, existing, candidates).map { it.videoId }
        )
    }

    @Test fun interleavesArtistsInsteadOfClusteringTheSameArtistInUpNext() {
        val seed = track("seed0000001", "Seed Song", "Seed Artist")
        val candidates = listOf(
            track("artistA00001", "A One", "Artist A"),
            track("artistA00002", "A Two", "Artist A"),
            track("artistA00003", "A Three", "Artist A"),
            track("artistB00001", "B One", "Artist B"),
            track("artistC00001", "C One", "Artist C")
        )
        assertEquals(
            listOf("artistA00001", "artistB00001", "artistC00001", "artistA00002"),
            AudioRadioPolicy.select(seed, emptyList(), candidates).map { it.videoId }
        )
    }

    @Test fun usesStableArtistIdsToMergeDifferentDisplayAliases() {
        val seed = track("seed0000001", "Seed Song", "Seed Artist")
        val candidates = listOf(
            AudioTrack("artistA00001", "A One", "Artist A", "UC-artist-a", null, 180_000L, "https://www.youtube.com/watch?v=artistA00001"),
            AudioTrack("artistA00002", "A Two", "A. Artist", "UC-artist-a", null, 180_000L, "https://www.youtube.com/watch?v=artistA00002"),
            track("artistB00001", "B One", "Artist B")
        )
        assertEquals(
            listOf("artistA00001", "artistB00001", "artistA00002"),
            AudioRadioPolicy.select(seed, emptyList(), candidates).map { it.videoId }
        )
    }

    @Test fun matchesStableIdsAgainstExistingNameOnlyQueueEntries() {
        val seed = track("seed0000001", "Seed Song", "Seed Artist")
        val existing = listOf(track("queued000001", "Artist A Existing", "Artist A"))
        val candidates = listOf(
            AudioTrack("artistA00001", "A One", "Artist A", "UC-artist-a", null, 180_000L, "https://www.youtube.com/watch?v=artistA00001"),
            AudioTrack("artistA00002", "A Two", "Artist A", "UC-artist-a", null, 180_000L, "https://www.youtube.com/watch?v=artistA00002"),
            track("artistB00001", "B One", "Artist B")
        )
        assertEquals(
            listOf("artistB00001", "artistA00001"),
            AudioRadioPolicy.select(seed, existing, candidates).map { it.videoId }
        )
    }

    @Test fun treatsTopicAndVevoAsTheSameArtistForDiversityLimit() {
        val seed = track("seed0000001", "Seed Song", "Seed Artist")
        val candidates = listOf(
            track("fresh000001", "Song One", "Artist A - Topic"),
            track("fresh000002", "Song Two", "Artist A VEVO"),
            track("fresh000003", "Song Three", "Artist A"),
            track("fresh000004", "Song Four", "Artist B")
        )
        assertEquals(
            listOf("fresh000001", "fresh000004", "fresh000002"),
            AudioRadioPolicy.select(seed, emptyList(), candidates).map { it.videoId }
        )
    }

    @Test fun countsTheSeedOnlyOnceWhenItIsAlreadyInTheQueue() {
        val seed = track("seed0000001", "Seed Song", "Artist A")
        val candidates = listOf(
            track("fresh000001", "Another Song", "Artist A - Topic"),
            track("fresh000002", "Third Song", "Artist A VEVO")
        )
        assertEquals(
            listOf("fresh000001"),
            AudioRadioPolicy.select(seed, listOf(seed), candidates).map { it.videoId }
        )
    }

    @Test fun preservesDistinctLiveRemixAndCoverVersions() {
        val seed = track("seed0000001", "Midnight City", "M83")
        val candidates = listOf(
            track("live00000001", "Midnight City (Live)", "M83"),
            track("remix0000001", "Midnight City - Remix", "M83"),
            track("cover0000001", "Midnight City (Cover)", "Another Artist")
        )
        assertEquals(
            listOf("live00000001", "cover0000001", "remix0000001"),
            AudioRadioPolicy.select(
                seed, emptyList(), candidates, maxTracksPerArtist = 3
            ).map { it.videoId }
        )
    }

    @Test fun preservesMeaningfulVideoAndAudioWordsInsideSongTitles() {
        assertEquals(
            listOf("video games", "audio"),
            listOf(
                track("video000001", "Video Games", "Artist A"),
                track("audio000001", "Audio", "Artist B")
            ).map { AudioRadioPolicy.normalizeTitle(it.title, it.artistName) }
        )
    }

    @Test fun capsResultCount() {
        val seed = track("seed0000001", "Seed Song", "Seed Artist")
        val candidates = listOf(
            track("fresh000002", "Song Two", "Artist B"),
            track("fresh000003", "Song Three", "Artist C")
        )
        assertEquals(
            listOf("fresh000002"),
            AudioRadioPolicy.select(seed, emptyList(), candidates, limit = 1).map { it.videoId }
        )
    }
}
