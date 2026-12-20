package app.vidxtube.feature.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import app.vidxtube.core.database.VidXtubeDatabase
import app.vidxtube.core.database.SubscriptionEntity
import app.vidxtube.core.database.FeedItemEntity
import app.vidxtube.core.model.Video
import app.vidxtube.core.network.YouTubeRssRepository
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

private val discoveryTopics = listOf(
    "Music", "Gaming", "News", "Technology", "Movies", "Sports",
    "Education", "Podcasts", "Live music"
)

@Composable
fun HomeScreen(onSearch: (String) -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Text("Discover", style = MaterialTheme.typography.headlineLarge)
        Text("Find videos, creators and topics.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Surface(
            modifier = Modifier.fillMaxWidth().clickable { onSearch("") },
            color = MaterialTheme.colorScheme.surface,
            shape = MaterialTheme.shapes.large,
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Search, contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(12.dp))
                Text("Search videos on YouTube", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Text("Explore topics", style = MaterialTheme.typography.titleLarge)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(discoveryTopics) { topic ->
                SuggestionChip(onClick = { onSearch(topic) }, label = { Text(topic) })
            }
        }
        HorizontalDivider()
        Column(
            Modifier.fillMaxWidth().weight(1f),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("Your next favourite video starts here",
                style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            Text("Choose a topic above or search for anything. Your results will appear in a clean watch feed.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(14.dp))
            Button(onClick = { onSearch("") }) { Text("Search videos") }
        }
    }
}

@Composable
fun ExploreScreen(onSearch: (String) -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("Explore", style = MaterialTheme.typography.headlineLarge)
        Text("Browse by interest", color = MaterialTheme.colorScheme.onSurfaceVariant)
        discoveryTopics.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { topic ->
                    ElevatedCard(
                        modifier = Modifier.weight(1f).clickable { onSearch(topic) }
                    ) {
                        Text(topic, Modifier.padding(horizontal = 16.dp, vertical = 22.dp),
                            style = MaterialTheme.typography.titleMedium)
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
fun SubscriptionsScreen(database: VidXtubeDatabase, onVideo: (Video) -> Unit) {
    val scope = rememberCoroutineScope()
    val dao = remember(database) { database.dao() }
    val subscriptions by dao.observeSubscriptions().collectAsState(initial = emptyList())
    val feed by dao.observeFeed(150).collectAsState(initial = emptyList())
    var channelId by remember { mutableStateOf("") }
    var channelName by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var refreshing by remember { mutableStateOf(false) }
    val rss = remember { YouTubeRssRepository() }

    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item { Text("Subscriptions", style = MaterialTheme.typography.headlineLarge) }
        item {
            Text("Follow public YouTube channels with their channel ID. New uploads are fetched from each channel's public RSS feed.",
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item {
            OutlinedTextField(channelName, { channelName = it }, label = { Text("Channel name") }, modifier = Modifier.fillMaxWidth())
        }
        item {
            OutlinedTextField(channelId, { channelId = it.trim() }, label = { Text("YouTube channel ID (UC…)") }, modifier = Modifier.fillMaxWidth())
        }
        item {
            Button(onClick = {
                val id = channelId.trim()
                if (!id.matches(Regex("UC[A-Za-z0-9_-]{20,}"))) {
                    message = "Enter a valid public YouTube channel ID."
                } else {
                    scope.launch {
                        runCatching {
                            dao.saveSubscription(
                                SubscriptionEntity(id, channelName.trim().ifBlank { id },
                                    "https://www.youtube.com/feeds/videos.xml?channel_id=$id", null,
                                    System.currentTimeMillis())
                            )
                        }.onSuccess { channelId = ""; channelName = ""; message = "Subscription saved on this device." }
                            .onFailure { message = it.localizedMessage ?: "Could not save subscription." }
                    }
                }
            }, modifier = Modifier.fillMaxWidth()) { Text("Add subscription") }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Following (${subscriptions.size})", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                TextButton(enabled = subscriptions.isNotEmpty() && !refreshing, onClick = {
                    scope.launch {
                        refreshing = true
                        message = null
                        var updated = 0
                        val failures = mutableListOf<String>()
                        try {
                            subscriptions.forEach { subscription ->
                                val result = rss.latestForChannel(subscription.channelId)
                                result.onSuccess { videos ->
                                    dao.cacheFeed(videos.map { video ->
                                        FeedItemEntity(video.id, subscription.channelId, video.title,
                                            video.thumbnailUrl, video.publishedAtEpochMs, video.url)
                                    })
                                    updated += videos.size
                                }.onFailure { failures += "${subscription.channelName}: ${it.message ?: "feed unavailable"}" }
                            }
                            message = if (failures.isEmpty()) "Updated $updated videos from your channels."
                                else "Updated $updated videos; ${failures.size} channel feed(s) failed."
                        } finally {
                            refreshing = false
                        }
                    }
                }) { Text(if (refreshing) "Refreshing…" else "Refresh feeds") }
            }
        }
        if (subscriptions.isEmpty()) {
            item { Text("No channels followed yet.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        } else {
            items(subscriptions, key = { "sub:${it.channelId}" }) { item ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(item.channelName, style = MaterialTheme.typography.titleSmall)
                        Text(item.channelId, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(onClick = {
                        scope.launch {
                            dao.removeSubscription(item.channelId)
                            dao.removeChannelFeed(item.channelId)
                        }
                    }) { Text("Remove") }
                }
            }
        }
        message?.let { status ->
            item { Text(status, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        item { HorizontalDivider(); Text("Latest uploads", style = MaterialTheme.typography.titleLarge) }
        if (feed.isEmpty()) {
            item { Text("Refresh feeds to load recent public uploads.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        } else {
            val channelNames = subscriptions.associate { it.channelId to it.channelName }
            items(feed, key = { "feed:${it.videoId}" }) { item ->
                Column(Modifier.fillMaxWidth().clickable {
                    onVideo(
                        Video(item.videoId, item.title, item.channelId,
                            channelNames[item.channelId], item.thumbnailUrl, null,
                            item.publishedAt, null, item.videoUrl)
                    )
                }.padding(vertical = 8.dp)) {
                    Text(item.title, style = MaterialTheme.typography.titleSmall)
                    Text(channelNames[item.channelId] ?: item.channelId,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                HorizontalDivider()
            }
        }
    }
}

@Composable
fun LibraryScreen(database: VidXtubeDatabase, onVideo: (Video) -> Unit) {
    val dao = remember(database) { database.dao() }
    val scope = rememberCoroutineScope()
    val history by dao.observeHistory().collectAsState(initial = emptyList())
    val saved by dao.observeSavedVideos().collectAsState(initial = emptyList())
    val playlists by dao.observePlaylists().collectAsState(initial = emptyList())
    var selectedTab by remember { mutableIntStateOf(0) }
    var playlistName by remember { mutableStateOf("") }
    var selectedPlaylistId by remember { mutableStateOf<String?>(null) }
    val playlistVideosFlow = remember(selectedPlaylistId) {
        selectedPlaylistId?.let { dao.observePlaylistVideos(it) }
            ?: kotlinx.coroutines.flow.flowOf(emptyList())
    }
    val playlistVideos by playlistVideosFlow.collectAsState(initial = emptyList())

    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 16.dp)) {
        Text("Your library", style = MaterialTheme.typography.headlineLarge)
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = selectedTab == 0, onClick = { selectedTab = 0; selectedPlaylistId = null }, label = { Text("Saved (${saved.size})") })
            FilterChip(selected = selectedTab == 1, onClick = { selectedTab = 1; selectedPlaylistId = null }, label = { Text("History (${history.size})") })
            FilterChip(selected = selectedTab == 2, onClick = { selectedTab = 2; selectedPlaylistId = null }, label = { Text("Playlists (${playlists.size})") })
        }
        Spacer(Modifier.height(10.dp))
        when (selectedTab) {
            0 -> {
                if (saved.isEmpty()) Text("Saved videos will appear here.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                LazyColumn(Modifier.weight(1f)) {
                    items(saved, key = { it.videoId }) { item ->
                        Row(Modifier.fillMaxWidth().clickable {
                            onVideo(Video(item.videoId, item.title, null, null, null, null,
                                url = item.videoUrl))
                        }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(item.title, style = MaterialTheme.typography.titleSmall)
                                Text(item.videoUrl, style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                            }
                            TextButton(onClick = { scope.launch { dao.removeSavedVideo(item.videoId) } }) { Text("Remove") }
                        }
                        HorizontalDivider()
                    }
                }
            }
            1 -> {
                if (history.isEmpty()) Text("Videos you play will appear here.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                LazyColumn(Modifier.weight(1f)) {
                    items(history, key = { it.videoId }) { item ->
                        Column(Modifier.fillMaxWidth().clickable {
                            onVideo(Video(item.videoId, item.title, null, item.channelName,
                                item.thumbnailUrl, item.durationMs?.div(1000L), url = "https://www.youtube.com/watch?v=${item.videoId}"))
                        }.padding(vertical = 8.dp)) {
                            Text(item.title, style = MaterialTheme.typography.titleSmall)
                            Text("${item.channelName ?: "Unknown channel"} · Resume at ${formatResume(item.resumePositionMs)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        HorizontalDivider()
                    }
                }
                if (history.isNotEmpty()) TextButton(onClick = { scope.launch { dao.clearHistory() } }) {
                    Text("Clear watch history")
                }
            }
            else -> {
                if (selectedPlaylistId == null) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(playlistName, { playlistName = it }, label = { Text("New playlist") }, modifier = Modifier.weight(1f), singleLine = true)
                        Button(enabled = playlistName.isNotBlank(), onClick = {
                            val title = playlistName.trim()
                            scope.launch {
                                val id = java.util.UUID.randomUUID().toString()
                                dao.createPlaylist(app.vidxtube.core.database.PlaylistEntity(id, title, System.currentTimeMillis()))
                                playlistName = ""
                                selectedPlaylistId = id
                            }
                        }) { Text("Create") }
                    }
                    Spacer(Modifier.height(8.dp))
                    if (playlists.isEmpty()) Text("Create a playlist to organize videos on this device.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    LazyColumn(Modifier.weight(1f)) {
                        items(playlists, key = { it.playlistId }) { playlist ->
                            Row(Modifier.fillMaxWidth().clickable { selectedPlaylistId = playlist.playlistId }
                                .padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(playlist.title, style = MaterialTheme.typography.titleMedium)
                                    Text("Created ${java.text.DateFormat.getDateInstance().format(java.util.Date(playlist.createdAt))}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                TextButton(onClick = { scope.launch { dao.clearPlaylistVideos(playlist.playlistId); dao.removePlaylist(playlist.playlistId) } }) { Text("Delete") }
                            }
                            HorizontalDivider()
                        }
                    }
                } else {
                    val playlist = playlists.firstOrNull { it.playlistId == selectedPlaylistId }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { selectedPlaylistId = null }) { Text("← Playlists") }
                        Text(playlist?.title ?: "Playlist", style = MaterialTheme.typography.titleLarge)
                    }
                    if (playlistVideos.isEmpty()) Text("This playlist is empty. Add videos from the watch screen.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    LazyColumn(Modifier.weight(1f)) {
                        items(playlistVideos, key = { it.videoId }) { item ->
                            Row(Modifier.fillMaxWidth().clickable {
                                onVideo(Video(item.videoId, item.title, null, item.channelName,
                                    item.thumbnailUrl, item.durationSeconds,
                                    url = item.videoUrl.ifBlank { "https://www.youtube.com/watch?v=${item.videoId}" }))
                            }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(item.title.ifBlank { item.videoId }, style = MaterialTheme.typography.titleSmall)
                                    Text(item.channelName ?: "Video", style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                TextButton(onClick = { scope.launch { dao.removePlaylistVideo(item.playlistId, item.videoId) } }) { Text("Remove") }
                            }
                            HorizontalDivider()
                        }
                    }
                }
            }
        }
    }
}

private fun formatResume(positionMs: Long): String {
    val totalSeconds = (positionMs.coerceAtLeast(0L) / 1000L).toInt()
    return "%d:%02d".format(totalSeconds / 60, totalSeconds % 60)
}
