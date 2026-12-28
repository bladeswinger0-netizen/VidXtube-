package app.vidxtube.core.database

import androidx.room.withTransaction
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Copies every Vidxly-owned record from the retained shared database.
 * The completion marker and imported rows are committed atomically.
 * The legacy database is never modified or deleted by this importer.
 */
object VidxlyLegacyImporter {
    private const val KEY = "vidxly_video_v1_complete"
    private val migrationMutex = Mutex()

    private data class Snapshot(
        val subscriptions: List<SubscriptionEntity>,
        val feed: List<FeedItemEntity>,
        val history: List<WatchHistoryEntity>,
        val playlists: List<PlaylistEntity>,
        val playlistVideos: List<PlaylistVideoEntity>,
        val savedVideos: List<SavedVideoEntity>,
        val queue: List<QueueItemEntity>,
        val preferences: List<BhavishyaPreferenceEntity>
    )

    suspend fun migrateIfNeeded(legacy: VidXtubeDatabase, destination: VidxlyVault): Boolean =
        migrationMutex.withLock {
            val target = destination.dao()
            if (target.isMigrationComplete(KEY)) return@withLock false

            val snapshot = legacy.withTransaction {
                val source = legacy.dao()
                Snapshot(
                    subscriptions = source.snapshotSubscriptions(),
                    feed = source.snapshotFeedItems(),
                    history = source.snapshotWatchHistory(),
                    playlists = source.snapshotPlaylists(),
                    playlistVideos = source.snapshotPlaylistVideos(),
                    savedVideos = source.snapshotSavedVideos(),
                    queue = source.snapshotPlaybackQueue(),
                    preferences = source.snapshotBhavishyaPreferences()
                )
            }

            var imported = false
            destination.withTransaction {
                if (!target.isMigrationComplete(KEY)) {
                    if (snapshot.subscriptions.isNotEmpty()) target.importSubscriptions(snapshot.subscriptions)
                    if (snapshot.feed.isNotEmpty()) target.importFeedItems(snapshot.feed)
                    if (snapshot.history.isNotEmpty()) target.importHistory(snapshot.history)
                    if (snapshot.playlists.isNotEmpty()) target.importPlaylists(snapshot.playlists)
                    if (snapshot.playlistVideos.isNotEmpty()) target.importPlaylistVideos(snapshot.playlistVideos)
                    if (snapshot.savedVideos.isNotEmpty()) target.importSavedVideos(snapshot.savedVideos)
                    target.clearPlaybackQueue()
                    if (snapshot.queue.isNotEmpty()) target.importQueue(snapshot.queue)
                    if (snapshot.preferences.isNotEmpty()) target.importBhavishyaPreferences(snapshot.preferences)
                    imported = target.markMigrationComplete(
                        VidxlyMigrationStateEntity(KEY, System.currentTimeMillis())
                    ) != -1L
                }
            }
            val actual = Snapshot(
                target.snapshotSubscriptions(), target.snapshotFeedItems(), target.snapshotHistory(),
                target.snapshotPlaylists(), target.snapshotPlaylistVideos(), target.snapshotSavedVideos(),
                target.snapshotQueue(), target.snapshotBhavishyaPreferences()
            )
            check(snapshot.isSubsetOf(actual)) { "Vidxly legacy import verification failed; source database must be retained." }
            imported
        }

    private fun Snapshot.isSubsetOf(other: Snapshot): Boolean =
        subscriptions.all { it in other.subscriptions } &&
        feed.all { it in other.feed } && history.all { it in other.history } &&
        playlists.all { it in other.playlists } && playlistVideos.all { it in other.playlistVideos } &&
        savedVideos.all { it in other.savedVideos } && queue.all { it in other.queue } &&
        preferences.all { it in other.preferences }
}
