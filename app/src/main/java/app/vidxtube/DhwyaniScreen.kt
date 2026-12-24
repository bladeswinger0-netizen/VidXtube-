package app.vidxtube

import android.content.ComponentName
import android.os.Handler
import android.os.Looper
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material3.AlertDialog
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import app.vidxtube.core.player.VidXtubePlaybackService
import com.google.common.util.concurrent.ListenableFuture
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.vidxtube.core.database.AudioHistoryEntity
import app.vidxtube.core.database.AudioLibraryEntity
import app.vidxtube.core.database.VidXtubeDatabase
import app.vidxtube.core.extractor.YouTubeMusicRepository
import app.vidxtube.core.model.AudioTrack
import app.vidxtube.core.model.SearchContinuation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@androidx.annotation.OptIn(markerClass = [UnstableApi::class])
@Composable
internal fun DhwyaniScreen(
    database: VidXtubeDatabase,
    onPlay: (AudioTrack) -> Unit,
    modifier: Modifier = Modifier
) {
    val repository = remember { YouTubeMusicRepository() }
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current
    var controller by remember { mutableStateOf<MediaController?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var nowPlayingOpen by rememberSaveable { mutableStateOf(false) }

    DisposableEffect(context) {
        val token = SessionToken(
            context.applicationContext,
            ComponentName(context.applicationContext, VidXtubePlaybackService::class.java)
        )
        val future: ListenableFuture<MediaController> =
            MediaController.Builder(context.applicationContext, token).buildAsync()
        future.addListener({
            runCatching { controller = future.get() }
        }, java.util.concurrent.Executor { command ->
            Handler(Looper.getMainLooper()).post(command)
        })
        onDispose { MediaController.releaseFuture(future) }
    }

    val activeController = controller
    DisposableEffect(activeController) {
        val listener = activeController?.let { player ->
            object : Player.Listener {
                override fun onIsPlayingChanged(playing: Boolean) {
                    isPlaying = playing
                }
                override fun onMediaMetadataChanged(mediaMetadata: androidx.media3.common.MediaMetadata) {
                    isPlaying = player.isPlaying
                }
            }.also {
                isPlaying = player.isPlaying
                player.addListener(it)
            }
        }
        onDispose { if (listener != null) activeController?.removeListener(listener) }
    }
    var query by remember { mutableStateOf("") }
    var tracks by remember { mutableStateOf(emptyList<AudioTrack>()) }
    var loading by remember { mutableStateOf(false) }
    var loadingMore by remember { mutableStateOf(false) }
    var searched by remember { mutableStateOf(false) }
    var continuation by remember { mutableStateOf<SearchContinuation?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var libraryOpen by rememberSaveable { mutableStateOf(false) }
    val savedTracks by database.dao().observeAudioLibrary().collectAsState(initial = emptyList())
    val savedIds = remember(savedTracks) { savedTracks.map { it.videoId }.toSet() }

    fun search() {
        val term = query.trim()
        if (term.isEmpty() || loading) return
        scope.launch {
            loading = true
            searched = true
            error = null
            tracks = emptyList()
            try {
                val page = repository.searchSongs(term)
                tracks = page.tracks
                continuation = page.continuation
                if (tracks.isEmpty()) error = "No song results were returned for this search."
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                error = failure.localizedMessage?.takeIf(String::isNotBlank)
                    ?: "YouTube Music search could not be completed."
            } finally {
                loading = false
            }
        }
    }

    fun loadMore() {
        val next = continuation ?: return
        if (loading || loadingMore) return
        scope.launch {
            loadingMore = true
            error = null
            try {
                val page = repository.searchSongs(query.trim(), next)
                tracks = (tracks + page.tracks).distinctBy(AudioTrack::videoId)
                continuation = page.continuation
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                error = failure.localizedMessage?.takeIf(String::isNotBlank)
                    ?: "More music results could not be loaded."
            } finally {
                loadingMore = false
            }
        }
    }

    Column(
        modifier = modifier.fillMaxSize().background(Color(0xFF090711)).padding(horizontal = 18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.padding(top = 18.dp)) {
            Text(
                "DHWYANI",
                color = Color(0xFFE9C77A),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                "A different way to feel every sound.",
                color = Color(0xFFF8F2FF),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                "Your YouTube music space",
                color = Color(0xFFAAA2B9),
                style = MaterialTheme.typography.bodyMedium
            )
        }

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            shape = RoundedCornerShape(18.dp),
            placeholder = { Text("Search songs, artists…") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            trailingIcon = {
                IconButton(onClick = ::search, enabled = query.isNotBlank() && !loading) {
                    Icon(Icons.Default.PlayArrow, contentDescription = "Search music")
                }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { search() })
        )

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = !libraryOpen, onClick = { libraryOpen = false }, label = { Text("Discover") })
            FilterChip(selected = libraryOpen, onClick = { libraryOpen = true }, label = { Text("Your library") })
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (libraryOpen) "SAVED SONGS" else "SONGS", color = Color(0xFFE9C77A), fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.weight(1f))
            Text("Powered by YouTube Music search", color = Color(0xFF827A91),
                style = MaterialTheme.typography.labelSmall)
        }

        when {
            libraryOpen -> {
                if (savedTracks.isEmpty()) {
                    Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                        Text("Songs you save will live here.", color = Color(0xFFAAA2B9))
                    }
                } else LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(savedTracks, key = AudioLibraryEntity::videoId) { saved ->
                        Row(
                            modifier = Modifier.fillMaxWidth().background(Color(0xFF171320), RoundedCornerShape(16.dp))
                                .clickable { onPlay(AudioTrack(saved.videoId, saved.title, saved.artistName, saved.artistId, saved.artworkUrl, saved.durationMs, saved.watchUrl)) }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(Icons.Default.MusicNote, contentDescription = null, tint = Color(0xFFE9C77A), modifier = Modifier.size(36.dp))
                            Column(Modifier.weight(1f)) {
                                Text(saved.title, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(saved.artistName ?: "YouTube artist", color = Color(0xFFAAA2B9), maxLines = 1)
                            }
                            IconButton(onClick = { scope.launch { database.dao().removeAudioTrack(saved.videoId) } }) {
                                Icon(Icons.Default.Favorite, contentDescription = "Remove from library", tint = Color(0xFFE9C77A))
                            }
                        }
                    }
                }
            }
            loading -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Color(0xFFE9C77A))
            }
            error != null -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Text(error.orEmpty(), color = Color(0xFFC7BED4), style = MaterialTheme.typography.bodyMedium)
            }
            !searched -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Default.MusicNote, contentDescription = null, tint = Color(0xFFE9C77A),
                        modifier = Modifier.size(42.dp))
                    Text("Find the music you came for.", color = Color(0xFFD9D1E4),
                        style = MaterialTheme.typography.titleMedium)
                    Text("Search YouTube Music to start listening.", color = Color(0xFF8F879E),
                        style = MaterialTheme.typography.bodySmall)
                }
            }
            else -> LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(tracks, key = AudioTrack::videoId) { track ->
                    Row(
                        modifier = Modifier.fillMaxWidth()
                            .background(Color(0xFF171320), RoundedCornerShape(16.dp))
                            .clickable {
                                scope.launch {
                                    database.dao().recordAudioHistory(AudioHistoryEntity(
                                        videoId = track.videoId, title = track.title, artistName = track.artistName,
                                        artworkUrl = track.artworkUrl, durationMs = track.durationMs,
                                        watchUrl = track.watchUrl, playedAt = System.currentTimeMillis()
                                    ))
                                }
                                onPlay(track)
                            }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier.size(52.dp)
                                .background(
                                    Brush.linearGradient(listOf(Color(0xFF7654A8), Color(0xFF28203A))),
                                    RoundedCornerShape(12.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.MusicNote, contentDescription = null, tint = Color(0xFFFFE6AE))
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(track.title, color = Color.White, maxLines = 1,
                                overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                            Text(track.artistName ?: "YouTube artist", color = Color(0xFFAAA2B9),
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodySmall)
                        }
                        IconButton(onClick = {
                            scope.launch {
                                if (track.videoId in savedIds) database.dao().removeAudioTrack(track.videoId)
                                else database.dao().saveAudioTrack(AudioLibraryEntity(
                                    videoId = track.videoId, title = track.title, artistName = track.artistName,
                                    artistId = track.artistId, artworkUrl = track.artworkUrl, durationMs = track.durationMs,
                                    watchUrl = track.watchUrl, savedAt = System.currentTimeMillis()
                                ))
                            }
                        }) {
                            Icon(if (track.videoId in savedIds) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                contentDescription = if (track.videoId in savedIds) "Remove from library" else "Save to library",
                                tint = Color(0xFFE9C77A))
                        }
                    }
                }
                if (continuation != null) {
                    item {
                        TextButton(
                            onClick = ::loadMore,
                            enabled = !loadingMore,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
                        ) {
                            if (loadingMore) CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = Color(0xFFE9C77A),
                                strokeWidth = 2.dp
                            ) else Text("Load more songs", color = Color(0xFFE9C77A))
                        }
                    }
                }
                item { Spacer(Modifier.height(24.dp)) }
            }
        }

        val playingTitle = activeController?.mediaMetadata?.title?.toString()
            ?.takeIf(String::isNotBlank)
        val playingArtist = activeController?.mediaMetadata?.artist?.toString()
            ?.takeIf(String::isNotBlank)
        if (activeController?.currentMediaItem != null) {
            Surface(
                modifier = Modifier.fillMaxWidth().clickable { nowPlayingOpen = true },
                color = Color(0xFF21172E),
                shape = RoundedCornerShape(18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(Icons.Default.MusicNote, contentDescription = null,
                        tint = Color(0xFFE9C77A), modifier = Modifier.size(34.dp))
                    Column(Modifier.weight(1f)) {
                        Text(playingTitle ?: "Now playing", color = Color.White,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                            fontWeight = FontWeight.SemiBold)
                        Text(playingArtist ?: "YouTube audio", color = Color(0xFFAAA2B9),
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodySmall)
                    }
                    IconButton(onClick = {
                        if (activeController.isPlaying) activeController.pause() else activeController.play()
                    }) {
                        Icon(if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = Color(0xFFE9C77A))
                    }
                }
            }
        }
        if (nowPlayingOpen && activeController?.currentMediaItem != null) {
            AlertDialog(
                onDismissRequest = { nowPlayingOpen = false },
                containerColor = Color(0xFF171120),
                title = {
                    Text(playingTitle ?: "Now playing", color = Color.White,
                        style = MaterialTheme.typography.titleLarge)
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(playingArtist ?: "YouTube audio", color = Color(0xFFB9AEC8))
                        Text("Playing through Dhwyani's shared media session.",
                            color = Color(0xFF8F879E), style = MaterialTheme.typography.bodySmall)
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        if (activeController.isPlaying) activeController.pause() else activeController.play()
                    }) {
                        Text(if (isPlaying) "Pause" else "Play", color = Color(0xFFE9C77A))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { nowPlayingOpen = false }) {
                        Text("Close", color = Color(0xFFB9AEC8))
                    }
                }
            )
        }
    }
}
