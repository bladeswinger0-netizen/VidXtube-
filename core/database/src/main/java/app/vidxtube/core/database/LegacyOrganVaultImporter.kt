package app.vidxtube.core.database

import android.content.Context
import androidx.room.Room
import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Imports pre-SQLCipher organ databases into the new encrypted vaults.
 * A source is quarantined only after its rows are verified in the destination
 * and its Room handle has been closed. Failed imports leave source files intact.
 */
object LegacyOrganVaultImporter {
    private const val VIDXLY_MARKER = "plaintext_vidxly_vault_import_v1"
    private const val SWARLYX_MARKER = "plaintext_swarlyx_vault_import_v1"

    suspend fun migrateExisting(context: Context, destinations: OrganVaultHandles) =
        withContext(Dispatchers.IO) {
            val app = context.applicationContext
            migrateVidxly(app, destinations.vidxlyDatabase)
            migrateSwarlyx(app, destinations.swarlyxDatabase)
        }

    private suspend fun migrateVidxly(context: Context, destination: VidxlyVault) {
        val name = "vidxly-vault.db"
        DatabaseRecovery.requireNoUnresolvedRecovery(context, name)
        val file = context.getDatabasePath(name)
        if (!file.exists()) {
            val hasSidecars = listOf("-wal", "-shm", "-journal")
                .map { File(file.path + it) }.any(File::exists)
            if (hasSidecars) {
                val receipt = DatabaseRecovery.quarantine(
                    context, name, "Orphaned Vidxly SQLite sidecars"
                )
                throw IllegalStateException(
                    "Vidxly legacy sidecars were preserved at ${receipt.recoveryDirectory.absolutePath}; " +
                        "automatic startup is blocked until recovery is resolved."
                )
            }
            return
        }
        check(FileHeader.isPlainSqlite(file)) {
            "Legacy Vidxly database has an unknown file signature; preserving it for manual recovery."
        }
        val source = Room.databaseBuilder(context, VidxlyVault::class.java, name)
            .addMigrations(VidxlyVaultMigrations.MIGRATION_1_2).build()
        val snapshot = try {
            source.withTransaction {
                val dao = source.dao()
                VidxlySnapshot(
                    dao.snapshotSubscriptions(), dao.snapshotFeedItems(), dao.snapshotHistory(),
                    dao.snapshotPlaylists(), dao.snapshotPlaylistVideos(), dao.snapshotSavedVideos(),
                    dao.snapshotQueue(), dao.snapshotBhavishyaPreferences()
                )
            }
        } catch (failure: Throwable) {
            runCatching { source.close() }
            if (DatabaseRecovery.isCorruptionFailure(failure)) {
                DatabaseRecovery.quarantine(context, name, "Corrupt legacy Vidxly vault; preserved for recovery")
            }
            throw failure
        }
        source.close()
        if (destination.dao().isMigrationComplete(VIDXLY_MARKER)) {
            DatabaseRecovery.quarantine(context, name, "Previously verified migration into encrypted Vidxly vault", requiresManualRecovery = false)
            return
        }

        destination.withTransaction {
            val dao = destination.dao()
            if (!dao.isMigrationComplete(VIDXLY_MARKER)) {
                dao.importSubscriptions(snapshot.subscriptions)
                dao.importFeedItems(snapshot.feed)
                dao.importHistory(snapshot.history)
                dao.importPlaylists(snapshot.playlists)
                dao.importPlaylistVideos(snapshot.playlistVideos)
                dao.importSavedVideos(snapshot.savedVideos)
                dao.clearPlaybackQueue()
                if (snapshot.queue.isNotEmpty()) dao.importQueue(snapshot.queue)
                dao.importBhavishyaPreferences(snapshot.preferences)
                dao.markMigrationComplete(VidxlyMigrationStateEntity(VIDXLY_MARKER, System.currentTimeMillis()))
            }
            val actual = VidxlySnapshot(
                dao.snapshotSubscriptions(), dao.snapshotFeedItems(), dao.snapshotHistory(),
                dao.snapshotPlaylists(), dao.snapshotPlaylistVideos(), dao.snapshotSavedVideos(),
                dao.snapshotQueue(), dao.snapshotBhavishyaPreferences()
            )
            check(snapshot.isSubsetOf(actual)) {
                "Vidxly encrypted import verification failed; plaintext source retained."
            }
        }
        DatabaseRecovery.quarantine(context, name, "Verified migration into encrypted Vidxly vault", requiresManualRecovery = false)
    }

    private suspend fun migrateSwarlyx(context: Context, destination: SwarlyxVault) {
        val name = "swarlyx-vault.db"
        val file = context.getDatabasePath(name)
        if (!file.exists()) {
            val hasSidecars = listOf("-wal", "-shm", "-journal")
                .map { File(file.path + it) }.any(File::exists)
            if (hasSidecars) {
                val receipt = DatabaseRecovery.quarantine(
                    context, name, "Orphaned Swarlyx SQLite sidecars"
                )
                throw IllegalStateException(
                    "Swarlyx legacy sidecars were preserved at ${receipt.recoveryDirectory.absolutePath}; " +
                        "automatic startup is blocked until recovery is resolved."
                )
            }
            return
        }
        check(FileHeader.isPlainSqlite(file)) {
            "Legacy Swarlyx database has an unknown file signature; preserving it for manual recovery."
        }
        val source = Room.databaseBuilder(context, SwarlyxVault::class.java, name)
            .addMigrations(SwarlyxVaultMigrations.MIGRATION_1_2).build()
        val snapshot = try {
            source.withTransaction {
                val dao = source.dao()
                SwarlyxSnapshot(
                    dao.snapshotLibrary(), dao.snapshotAudioQueue(), dao.snapshotAudioHistory(),
                    dao.snapshotLyrics(), dao.snapshotAudioPlaylists(),
                    dao.snapshotAudioPlaylistTracks(), dao.snapshotLyricsIndex()
                )
            }
        } catch (failure: Throwable) {
            runCatching { source.close() }
            if (DatabaseRecovery.isCorruptionFailure(failure)) {
                DatabaseRecovery.quarantine(context, name, "Corrupt legacy Swarlyx vault; preserved for recovery")
            }
            throw failure
        }
        source.close()
        if (destination.dao().isMigrationComplete(SWARLYX_MARKER)) {
            DatabaseRecovery.quarantine(context, name, "Previously verified migration into encrypted Swarlyx vault", requiresManualRecovery = false)
            return
        }

        destination.withTransaction {
            val dao = destination.dao()
            if (!dao.isMigrationComplete(SWARLYX_MARKER)) {
                dao.importLibrary(snapshot.library)
                dao.replaceQueue(snapshot.queue)
                dao.importHistory(snapshot.history)
                dao.importLyrics(snapshot.lyrics)
                dao.importPlaylists(snapshot.playlists)
                dao.importPlaylistTracks(snapshot.playlistTracks)
                dao.clearLyricsIndex()
                if (snapshot.lyricsIndex.isNotEmpty()) dao.importLyricsIndex(snapshot.lyricsIndex)
                dao.markMigrationComplete(SwarlyxMigrationStateEntity(SWARLYX_MARKER, System.currentTimeMillis()))
            }
            val actual = SwarlyxSnapshot(
                dao.snapshotLibrary(), dao.snapshotAudioQueue(), dao.snapshotAudioHistory(),
                dao.snapshotLyrics(), dao.snapshotAudioPlaylists(),
                dao.snapshotAudioPlaylistTracks(), dao.snapshotLyricsIndex()
            )
            check(snapshot.isSubsetOf(actual)) {
                "Swarlyx encrypted import verification failed; plaintext source retained."
            }
        }
        DatabaseRecovery.quarantine(context, name, "Verified migration into encrypted Swarlyx vault", requiresManualRecovery = false)
    }

    private data class VidxlySnapshot(
        val subscriptions: List<SubscriptionEntity>, val feed: List<FeedItemEntity>,
        val history: List<WatchHistoryEntity>, val playlists: List<PlaylistEntity>,
        val playlistVideos: List<PlaylistVideoEntity>, val savedVideos: List<SavedVideoEntity>,
        val queue: List<QueueItemEntity>, val preferences: List<BhavishyaPreferenceEntity>
    ) {
        fun isSubsetOf(other: VidxlySnapshot) =
            subscriptions.all { it in other.subscriptions } && feed.all { it in other.feed } &&
            history.all { it in other.history } && playlists.all { it in other.playlists } &&
            playlistVideos.all { it in other.playlistVideos } && savedVideos.all { it in other.savedVideos } &&
            queue.all { it in other.queue } && preferences.all { it in other.preferences }
    }

    private data class SwarlyxSnapshot(
        val library: List<AudioLibraryEntity>, val queue: List<AudioQueueEntity>,
        val history: List<AudioHistoryEntity>, val lyrics: List<LyricsCacheEntity>,
        val playlists: List<AudioPlaylistEntity>, val playlistTracks: List<AudioPlaylistTrackEntity>,
        val lyricsIndex: List<LyricsLineFtsEntity>
    ) {
        fun isSubsetOf(other: SwarlyxSnapshot) =
            library.all { it in other.library } && queue.all { it in other.queue } &&
            history.all { it in other.history } && lyrics.all { it in other.lyrics } &&
            playlists.all { it in other.playlists } && playlistTracks.all { it in other.playlistTracks } &&
            lyricsIndex.all { it in other.lyricsIndex }
    }
}
