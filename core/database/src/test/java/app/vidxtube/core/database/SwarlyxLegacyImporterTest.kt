package app.vidxtube.core.database

import androidx.room.Room
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SwarlyxLegacyImporterTest {
    private lateinit var legacy: VidXtubeDatabase
    private lateinit var destination: SwarlyxVault

    @Before
    fun setUp() {
        val context = RuntimeEnvironment.getApplication()
        legacy = Room.inMemoryDatabaseBuilder(context, VidXtubeDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        destination = Room.inMemoryDatabaseBuilder(context, SwarlyxVault::class.java)
            .allowMainThreadQueries()
            .addMigrations(SwarlyxVaultMigrations.MIGRATION_1_2)
            .build()
    }

    @After
    fun tearDown() {
        legacy.close()
        destination.close()
    }

    @Test
    fun importsAudioDataAndPreservesLegacySourceOnRepeatRun() = runBlocking {
        val source = legacy.dao()
        source.saveAudioTrack(
            AudioLibraryEntity("vid-library", "Library track", "Artist", "artist-id", null, 210_000L, "https://example.test/watch?v=vid-library", 10L)
        )
        source.saveAudioQueue(
            listOf(
                AudioQueueEntity("vid-second", "Second", "Artist", null, null, 180_000L, "https://example.test/watch?v=vid-second", 1),
                AudioQueueEntity("vid-first", "First", "Artist", null, null, 190_000L, "https://example.test/watch?v=vid-first", 0)
            )
        )
        source.recordAudioHistory(
            AudioHistoryEntity("vid-history", "History track", "Artist", null, 200_000L, "https://example.test/watch?v=vid-history", 99L)
        )
        source.saveLyricsCache(
            LyricsCacheEntity("vid-lyrics", "Rain song", "Artist", """Rain falls
Over the city
Rain falls""", "local-test", true)
        )
        source.createAudioPlaylist(AudioPlaylistEntity("playlist-one", "Road songs", 5L))
        source.addAudioPlaylistTrack(
            AudioPlaylistTrackEntity("playlist-one", "vid-playlist", "Playlist track", "Artist", null, null, 220_000L, "https://example.test/watch?v=vid-playlist", 0)
        )

        assertTrue(SwarlyxLegacyImporter.migrateIfNeeded(legacy, destination))
        val target = destination.dao()
        assertEquals("Library track", target.getAudioTrack("vid-library")?.title)
        assertEquals(listOf("vid-first", "vid-second"), target.getAudioQueue().map { it.videoId })
        assertEquals("History track", target.observeHistory(10).first().single().title)
        assertNotNull(target.getLyricsCache("vid-lyrics"))
        assertEquals("Road songs", target.observeAudioPlaylists().first().single().name)
        assertEquals("vid-playlist", target.observeAudioPlaylistTracks("playlist-one").first().single().videoId)
        assertTrue(target.searchCachedLyrics("rain", 10).any { it.videoId == "vid-lyrics" })

        // A second invocation is a no-op, and the original database remains readable.
        assertFalse(SwarlyxLegacyImporter.migrateIfNeeded(legacy, destination))
        assertEquals("Library track", source.snapshotAudioLibrary().single().title)
        assertEquals(2, source.snapshotAudioQueue().size)
        assertEquals("Road songs", source.snapshotAudioPlaylists().single().name)
    }
}
