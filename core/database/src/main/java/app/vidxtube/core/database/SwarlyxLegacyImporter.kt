package app.vidxtube.core.database

import android.content.Context
import androidx.room.withTransaction

/**
 * One-way, restart-safe import from the legacy shared Room database.
 *
 * The source database is read only and is never deleted, renamed, or altered.
 * Inserts are repeatable; the completion marker is written only after the
 * destination transaction commits successfully.
 */
object SwarlyxLegacyImporter {
    private const val PREFS = "srot_infinity_migrations"
    private const val KEY = "swarlyx_audio_v1_complete"

    suspend fun migrateIfNeeded(
        context: Context,
        legacy: VidXtubeDatabase,
        destination: SwarlyxVault
    ): Boolean {
        val preferences = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (preferences.getBoolean(KEY, false)) return false

        val source = legacy.dao()
        val library = source.snapshotAudioLibrary()
        val queue = source.snapshotAudioQueue()
        val history = source.snapshotAudioHistory()
        val lyrics = source.snapshotLyricsCache()
        val playlists = source.snapshotAudioPlaylists()
        val playlistTracks = source.snapshotAudioPlaylistTracks()

        destination.withTransaction {
            val target = destination.dao()
            if (library.isNotEmpty()) target.importLibrary(library)
            target.replaceQueue(queue)
            if (history.isNotEmpty()) target.importHistory(history)
            if (lyrics.isNotEmpty()) target.importLyrics(lyrics)
            if (playlists.isNotEmpty()) target.importPlaylists(playlists)
            if (playlistTracks.isNotEmpty()) target.importPlaylistTracks(playlistTracks)

            // Rebuild the searchable local line index from the already-cached
            // lyric text. This never fetches lyrics or persists stream URLs.
            val indexedLines = lyrics.flatMap { item ->
                item.rawLyrics.lineSequence()
                    .map(String::trim)
                    .filter(String::isNotBlank)
                    .distinct()
                    .map { line -> LyricsLineFtsEntity(item.videoId, line) }
                    .toList()
            }
            target.clearLyricsIndex()
            if (indexedLines.isNotEmpty()) target.importLyricsIndex(indexedLines)
        }

        check(preferences.edit().putBoolean(KEY, true).commit()) {
            "Swarlyx migration committed, but completion marker could not be persisted"
        }
        return true
    }
}
