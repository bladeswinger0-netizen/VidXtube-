package app.vidxtube.core.database

import androidx.room.withTransaction
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * One-way, restart-safe import from the legacy shared Room database.
 *
 * The source database is read-only. Destination data and the completion marker
 * commit in the same Room transaction, eliminating the crash window between a
 * successful import and a separate SharedPreferences write.
 */
object SwarlyxLegacyImporter {
    private const val KEY = "swarlyx_audio_v1_complete"
    private val migrationMutex = Mutex()

    private data class LegacySnapshot(
        val library: List<AudioLibraryEntity>,
        val queue: List<AudioQueueEntity>,
        val history: List<AudioHistoryEntity>,
        val lyrics: List<LyricsCacheEntity>,
        val playlists: List<AudioPlaylistEntity>,
        val playlistTracks: List<AudioPlaylistTrackEntity>
    )

    suspend fun migrateIfNeeded(
        legacy: VidXtubeDatabase,
        destination: SwarlyxVault
    ): Boolean = migrationMutex.withLock {
        val target = destination.dao()
        if (target.isMigrationComplete(KEY)) return@withLock false

        // Read all legacy tables under one source transaction so the imported
        // snapshot cannot mix rows from different points in concurrent writes.
        val snapshot = legacy.withTransaction {
            val source = legacy.dao()
            LegacySnapshot(
                library = source.snapshotAudioLibrary(),
                queue = source.snapshotAudioQueue(),
                history = source.snapshotAudioHistory(),
                lyrics = source.snapshotLyricsCache(),
                playlists = source.snapshotAudioPlaylists(),
                playlistTracks = source.snapshotAudioPlaylistTracks()
            )
        }

        var imported = false
        destination.withTransaction {
            // Re-check inside the write transaction before mutating destination.
            if (!target.isMigrationComplete(KEY)) {
                if (snapshot.library.isNotEmpty()) target.importLibrary(snapshot.library)
                target.replaceQueue(snapshot.queue)
                if (snapshot.history.isNotEmpty()) target.importHistory(snapshot.history)
                if (snapshot.lyrics.isNotEmpty()) target.importLyrics(snapshot.lyrics)
                if (snapshot.playlists.isNotEmpty()) target.importPlaylists(snapshot.playlists)
                if (snapshot.playlistTracks.isNotEmpty()) {
                    target.importPlaylistTracks(snapshot.playlistTracks)
                }

                // Rebuild searchable local lyric lines from cached text only.
                val indexedLines = snapshot.lyrics.flatMap { item ->
                    item.rawLyrics.lineSequence()
                        .map(String::trim)
                        .filter(String::isNotBlank)
                        .distinct()
                        .map { line -> LyricsLineFtsEntity(item.videoId, line) }
                        .toList()
                }
                target.clearLyricsIndex()
                if (indexedLines.isNotEmpty()) target.importLyricsIndex(indexedLines)

                imported = target.markMigrationComplete(
                    SwarlyxMigrationStateEntity(KEY, System.currentTimeMillis())
                ) != -1L
            }
        }
        val actualLibrary = target.snapshotLibrary()
        val actualQueue = target.snapshotAudioQueue()
        val actualHistory = target.snapshotAudioHistory()
        val actualLyrics = target.snapshotLyrics()
        val actualPlaylists = target.snapshotAudioPlaylists()
        val actualTracks = target.snapshotAudioPlaylistTracks()
        val actualLyricsIndex = target.snapshotLyricsIndex()
        val expectedLyricsIndex = snapshot.lyrics.flatMap { item ->
            item.rawLyrics.lineSequence().map(String::trim)
                .filter(String::isNotBlank).distinct()
                .map { line -> LyricsLineFtsEntity(item.videoId, line) }.toList()
        }
        check(expectedLyricsIndex.all { it in actualLyricsIndex } &&
            snapshot.library.all { it in actualLibrary } &&
            snapshot.queue.all { it in actualQueue } &&
            snapshot.history.all { it in actualHistory } &&
            snapshot.lyrics.all { it in actualLyrics } &&
            snapshot.playlists.all { it in actualPlaylists } &&
            snapshot.playlistTracks.all { it in actualTracks }) {
            "Swarlyx legacy import verification failed; source database must be retained."
        }
        imported
    }
}
