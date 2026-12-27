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

    @Test fun treatsTopicAndVevoAsTheSameArtistForDiversityLimit() {
        val seed = track("seed0000001", "Seed Song", "Seed Artist")
        val candidates = listOf(
            track("fresh000001", "Song One", "Artist A - Topic"),
            track("fresh000002", "Song Two", "Artist A VEVO"),
            track("fresh000003", "Song Three", "Artist A"),
            track("fresh000004", "Song Four", "Artist B")
        )
        assertEquals(
            listOf("fresh000001", "fresh000002", "fresh000004"),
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
            listOf("live00000001", "remix0000001", "cover0000001"),
            AudioRadioPolicy.select(
                seed, emptyList(), candidates, maxTracksPerArtist = 3
            ).map { it.videoId }
        )
    }

    @Test fun insertsRadioRecommendationsImmediatelyAfterTheActiveSeed() {
        val before = track("before00001", "Earlier Track", "Artist A")
        val seed = track("seed0000001", "Current Track", "Seed Artist")
        val searchNext = track("search00001", "Search Result Next", "Artist B")
        val searchLater = track("search00002", "Another Search Result", "Artist C")
        val radioOne = track("radio000001", "Relevant Radio One", "Artist D")
        val radioTwo = track("radio000002", "Relevant Radio Two", "Artist E")

        assertEquals(
            listOf("before00001", "seed0000001", "radio000001", "radio000002",
                "search00001", "search00002"),
            AudioRadioPolicy.insertAfterSeed(
                seed,
                listOf(before, seed, searchNext, searchLater),
                listOf(radioOne, radioTwo)
            ).map { it.videoId }
        )
    }

    @Test fun radioInsertionDeduplicatesAndDoesNotDuplicateTheSeed() {
        val seed = track("seed0000001", "Current Track", "Seed Artist")
        val queued = track("queued00001", "Already Queued", "Artist A")
        val radio = track("radio000001", "Radio Track", "Artist B")

        assertEquals(
            listOf("seed0000001", "radio000001", "queued00001"),
            AudioRadioPolicy.insertAfterSeed(
                seed,
                listOf(seed, queued),
                listOf(radio, queued, seed, radio)
            ).map { it.videoId }
        )
    }

    @Test fun radioInsertionRetainsTheSeedWhenItIsNotInTheSavedQueue() {
        val seed = track("seed0000001", "Current Track", "Seed Artist")
        val queued = track("queued00001", "Saved Track", "Artist A")
        val radio = track("radio000001", "Radio Track", "Artist B")

        assertEquals(
            listOf("seed0000001", "radio000001", "queued00001"),
            AudioRadioPolicy.insertAfterSeed(seed, listOf(queued), listOf(radio))
                .map { it.videoId }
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
