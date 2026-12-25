package app.vidxtube.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class AudioRadioPolicyTest {
    private fun track(id: String, title: String, artist: String) =
        AudioTrack(id, title, artist, null, null, 180_000L, "https://www.youtube.com/watch?v=$id")

    @Test fun removesSeedAndAlternateUploadsOfTheSameSong() {
        val seed = track("seed0000001", "Midnight City", "M83")
        val candidates = listOf(
            track("copy0000001", "Midnight City (Official Audio)", "M83 Topic"),
            track("copy0000002", "Midnight City - Live", "Another Artist"),
            track("fresh000001", "Intro", "The xx")
        )
        assertEquals(listOf("fresh000001"), AudioRadioPolicy.select(seed, emptyList(), candidates).map { it.videoId })
    }

    @Test fun removesDuplicateVideoIdsAndExistingQueueItems() {
        val seed = track("seed0000001", "Seed Song", "Seed Artist")
        val existing = listOf(track("queued00001", "Already Queued", "Artist A"))
        val candidates = listOf(
            existing.single(),
            track("queued00001", "Different Metadata", "Artist B"),
            track("fresh000001", "Fresh Song", "Artist B")
        )
        assertEquals(listOf("fresh000001"), AudioRadioPolicy.select(seed, existing, candidates).map { it.videoId })
    }

    @Test fun limitsRepeatedArtistsWhilePreservingCandidateOrder() {
        val seed = track("seed0000001", "Seed Song", "Seed Artist")
        val candidates = listOf(
            track("fresh000001", "Song One", "Artist A"),
            track("fresh000002", "Song Two", "Artist A"),
            track("fresh000003", "Song Three", "Artist A"),
            track("fresh000004", "Song Four", "Artist B")
        )
        assertEquals(
            listOf("fresh000001", "fresh000002", "fresh000004"),
            AudioRadioPolicy.select(seed, emptyList(), candidates).map { it.videoId }
        )
    }

    @Test fun capsResultCountAndHandlesBlankTitles() {
        val seed = track("seed0000001", "Seed Song", "Seed Artist")
        val candidates = listOf(
            track("fresh000001", "   ", "Artist A"),
            track("fresh000002", "Song Two", "Artist B"),
            track("fresh000003", "Song Three", "Artist C")
        )
        assertEquals(listOf("fresh000002"), AudioRadioPolicy.select(seed, emptyList(), candidates, limit = 1).map { it.videoId })
    }
}
