package app.vidxtube.core.database

import androidx.room.Room
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class VidxlyLegacyImporterTest {
    private lateinit var legacy: VidXtubeDatabase
    private lateinit var destination: VidxlyVault

    @Before
    fun setUp() {
        val context = RuntimeEnvironment.getApplication()
        legacy = Room.inMemoryDatabaseBuilder(context, VidXtubeDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        destination = Room.inMemoryDatabaseBuilder(context, VidxlyVault::class.java)
            .allowMainThreadQueries()
            .addMigrations(VidxlyVaultMigrations.MIGRATION_1_2)
            .build()
    }

    @After
    fun tearDown() {
        legacy.close()
        destination.close()
    }

    @Test
    fun importsAllVideoOrganRecordsAndIsRestartSafe() = runBlocking {
        val source = legacy.dao()
        source.saveSubscription(SubscriptionEntity("channel-1", "Channel One", "https://example.test/rss", null, 1L))
        source.cacheFeed(listOf(FeedItemEntity("video-1", "channel-1", "Video One", null, 2L, "https://example.test/watch?v=video-1")))
        source.recordHistory(WatchHistoryEntity("video-1", "Video One", "Channel One", null, 12_000L, 90_000L, 3L))
        source.createPlaylist(PlaylistEntity("playlist-1", "Watch later", 4L))
        source.addToPlaylist(PlaylistVideoEntity("playlist-1", "video-1", 0, "Video One", "https://example.test/watch?v=video-1"))
        source.saveVideo(SavedVideoEntity("video-2", "Saved", "https://example.test/watch?v=video-2", 5L))
        source.savePlaybackQueue(listOf(QueueItemEntity("video-3", "Queued", null, "Channel", null, 100L, "https://example.test/watch?v=video-3", 0)))
        source.saveBhavishyaPreference(BhavishyaPreferenceEntity("video", "video-1", "channel-1", 1, 6L))

        assertTrue(VidxlyLegacyImporter.migrateIfNeeded(legacy, destination))
        val target = destination.dao()
        assertEquals("Channel One", target.observeSubscriptions().first().single().channelName)
        assertEquals("Video One", target.observeFeed(10).first().single().title)
        assertEquals("Video One", target.observeHistory(10).first().single().title)
        assertEquals("Watch later", target.observePlaylists().first().single().title)
        assertEquals("video-1", target.observePlaylistVideos("playlist-1").first().single().videoId)
        assertEquals("Saved", target.observeSavedVideos().first().single().title)
        assertEquals("video-3", target.getPlaybackQueue().single().videoId)
        assertEquals(1, target.observeBhavishyaPreferences("video").first().single().feedback)

        assertFalse(VidxlyLegacyImporter.migrateIfNeeded(legacy, destination))
        assertEquals("Channel One", source.snapshotSubscriptions().single().channelName)
        assertEquals("video-3", source.snapshotPlaybackQueue().single().videoId)
    }
}
