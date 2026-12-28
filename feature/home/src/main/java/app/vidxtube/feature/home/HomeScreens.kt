package app.vidxtube.feature.home

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.Canvas
import androidx.compose.animation.core.*
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.layout.ContentScale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import app.vidxtube.core.community.CommunityApi
import java.net.HttpURLConnection
import java.net.URL

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import app.vidxtube.core.database.VidXtubeDatabase
import app.vidxtube.core.database.SubscriptionEntity
import app.vidxtube.core.database.FeedItemEntity
import app.vidxtube.core.model.Video
import app.vidxtube.core.model.DiscoveryFeedMode
import app.vidxtube.core.model.DiscoveryFeedPolicy
import app.vidxtube.core.model.SearchContinuation
import app.vidxtube.core.extractor.YouTubeSearchRepository
import app.vidxtube.core.network.YouTubeRssRepository
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp


@Composable
fun SrotInfinityBrandMark(modifier: Modifier = Modifier) {
    val motion = rememberInfiniteTransition(label = "srot-infinity-brand-motion")
    val phase by motion.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3_200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "brand-phase"
    )
    val orbitAngle by motion.animateFloat(
        initialValue = -28f,
        targetValue = 332f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12_000, easing = LinearEasing)
        ),
        label = "brand-orbit"
    )
    val lift = kotlin.math.sin(phase * Math.PI).toFloat()

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val radius = size.minDimension * 0.47f
            val center = Offset(size.width / 2f, size.height / 2f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF9A55FF).copy(alpha = 0.16f + lift * 0.13f),
                        Color(0xFFFFC45C).copy(alpha = 0.07f + lift * 0.05f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = radius * 1.45f
                ),
                radius = radius * 1.45f,
                center = center
            )
            drawCircle(
                color = Color(0xFFB78B52).copy(alpha = 0.42f + lift * 0.18f),
                radius = radius * 0.91f,
                center = center,
                style = Stroke(width = 1.dp.toPx())
            )
            drawArc(
                color = Color(0xFFC49AFF).copy(alpha = 0.72f),
                startAngle = orbitAngle,
                sweepAngle = 74f,
                useCenter = false,
                topLeft = Offset(center.x - radius * 0.98f, center.y - radius * 0.98f),
                size = Size(radius * 1.96f, radius * 1.96f),
                style = Stroke(width = 1.35.dp.toPx())
            )
        }
        Surface(
            modifier = Modifier.fillMaxSize(0.82f),
            shape = CircleShape,
            color = Color(0xFF080411),
            border = BorderStroke(1.dp, Color(0xFF59432F))
        ) {
            Image(
                painter = painterResource(R.drawable.ic_vidxsrot_peak_foreground),
                contentDescription = "SROT × INFINITY app icon",
                modifier = Modifier
                    .fillMaxSize()
                    .padding(3.dp)
                    .graphicsLayer {
                        translationY = -lift * 1.8.dp.toPx()
                        rotationZ = (lift - 0.5f) * 1.4f
                    }
            )
        }
    }
}

private val discoveryTopics = listOf(
    "Music", "Gaming", "News", "Technology", "Movies", "Sports",
    "Education", "Podcasts", "Live music"
)

@Composable
fun HomeScreen(
    database: VidXtubeDatabase,
    onVideo: (Video, List<Video>) -> Unit,
    onSearch: (String) -> Unit,
    onOpenSubscriptions: () -> Unit
) {
    val dao = remember(database) { database.dao() }
    val subscriptions by dao.observeSubscriptions().collectAsState(initial = emptyList())
    val feed by dao.observeFeed(150).collectAsState(initial = emptyList())
    val history by dao.observeHistory(300).collectAsState(initial = emptyList())
    val watchedVideoIds = remember(history) { history.map { it.videoId }.toSet() }
    var feedMode by rememberSaveable { mutableStateOf(DiscoveryFeedMode.LATEST) }
    val channelNames = remember(subscriptions) {
        subscriptions.associate { it.channelId to it.channelName }
    }
    val orderedVideos = remember(feed, channelNames, watchedVideoIds, feedMode) {
        val videos = feed.map { item ->
            Video(
                id = item.videoId,
                title = item.title,
                channelId = item.channelId,
                channelName = channelNames[item.channelId] ?: item.channelId,
                thumbnailUrl = item.thumbnailUrl,
                durationSeconds = null,
                publishedAtEpochMs = item.publishedAt,
                url = item.videoUrl.ifBlank { "https://www.youtube.com/watch?v=${item.videoId}" }
            )
        }
        DiscoveryFeedPolicy.order(videos, watchedVideoIds, feedMode)
    }
    // Apply trusted DeArrow branding to the subscribed-channel feed, not only the watch page.
    // Keep lookups bounded and cached so a large feed never fans out unbounded requests.
    val communityApi = remember { CommunityApi() }
    val brandedVideos by produceState(initialValue = emptyMap<String, Video>(), key1 = orderedVideos) {
        val semaphore = Semaphore(4)
        value = coroutineScope {
            orderedVideos.take(40).map { video ->
                async {
                    semaphore.withPermit {
                        val branding = communityApi.deArrowBranding(video.id).getOrNull()
                        val brandedTitle = branding?.title?.takeIf { it.isNotBlank() && it != video.title }
                        val brandedThumbnail = if (branding != null && !branding.thumbnailIsOriginal) {
                            branding.thumbnailTimestampSeconds?.let { communityApi.deArrowThumbnailUrl(video.id, it) }
                        } else null
                        if (brandedTitle != null || brandedThumbnail != null) {
                            video.id to video.copy(
                                title = brandedTitle ?: video.title,
                                thumbnailUrl = brandedThumbnail ?: video.thumbnailUrl
                            )
                        } else null
                    }
                }
            }.awaitAll().filterNotNull().toMap()
        }
    }
    val displayVideos = remember(orderedVideos, brandedVideos) {
        orderedVideos.map { brandedVideos[it.id] ?: it }
    }
    val displayVideosById = remember(displayVideos) { displayVideos.associateBy(Video::id) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        "SROT × INFINITY",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text("Home", style = MaterialTheme.typography.headlineMedium)
                    Text("Watch Without Limits. Discover Without Boundaries.", style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary)
                }
                SrotInfinityBrandMark(modifier = Modifier.size(58.dp))
            }
        }
        item {
            Surface(
                modifier = Modifier.fillMaxWidth().clickable { onSearch("") },
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surfaceVariant
            ) {
                Row(
                    Modifier.padding(horizontal = 16.dp, vertical = 15.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Search, contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        "Search YouTube",
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text("⌕", style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.primary)
                }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("YOUR CHANNELS", style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary)
                    Text(
                        if (subscriptions.isEmpty()) "Build your feed" else "Latest uploads",
                        style = MaterialTheme.typography.titleLarge
                    )
                }
                TextButton(onClick = onOpenSubscriptions) {
                    Text(if (subscriptions.isEmpty()) "Add channels" else "Manage")
                }
            }
        }
        if (feed.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = feedMode == DiscoveryFeedMode.LATEST,
                        onClick = { feedMode = DiscoveryFeedMode.LATEST },
                        label = { Text("Latest") }
                    )
                    FilterChip(
                        selected = feedMode == DiscoveryFeedMode.UNWATCHED,
                        onClick = { feedMode = DiscoveryFeedMode.UNWATCHED },
                        label = { Text("Unwatched") }
                    )
                    FilterChip(
                        selected = feedMode == DiscoveryFeedMode.CHANNEL_MIX,
                        onClick = { feedMode = DiscoveryFeedMode.CHANNEL_MIX },
                        label = { Text("Mix channels") }
                    )
                }
            }
        }
        if (subscriptions.isEmpty()) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.extraLarge,
                    color = MaterialTheme.colorScheme.surface,
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp, MaterialTheme.colorScheme.outlineVariant
                    )
                ) {
                    Column(
                        Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("A feed built from channels you choose",
                            style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Follow public YouTube channels to see their latest uploads here. Nothing is invented or ranked from hidden activity.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(onClick = onOpenSubscriptions) { Text("Add your first channel") }
                    }
                }
            }
        } else if (feed.isEmpty()) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Your channels are ready",
                            style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Refresh public channel feeds in Subscriptions to bring their latest uploads into Home.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(onClick = onOpenSubscriptions) { Text("Refresh subscriptions") }
                    }
                }
            }
        } else {
            items(orderedVideos, key = { "home-feed:${it.id}" }) { sourceVideo ->
                val video = displayVideosById[sourceVideo.id] ?: sourceVideo
                HomeFeedRow(
                    title = video.title,
                    channel = video.channelName
                        ?: video.channelId?.let(channelNames::get)
                        ?: "YouTube channel",
                    thumbnailUrl = video.thumbnailUrl,
                    publishedAt = video.publishedAtEpochMs,
                    onClick = { onVideo(video, displayVideos) }
                )
            }
        }
        item {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Explore something new", style = MaterialTheme.typography.titleLarge)
                Text("Search real YouTube results by topic or creator.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(discoveryTopics) { topic ->
                        SuggestionChip(onClick = { onSearch(topic) }, label = { Text(topic) })
                    }
                }
            }
        }
    }
}

private val homeThumbnailCache = LruCache<String, Bitmap>(12 * 1024)

@Composable
private fun HomeFeedRow(
    title: String,
    channel: String,
    thumbnailUrl: String?,
    publishedAt: Long?,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(
            1.dp, MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            HomeFeedThumbnail(thumbnailUrl)
            Column(
                Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        modifier = Modifier.size(30.dp),
                        shape = androidx.compose.foundation.shape.CircleShape,
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                channel.trim().firstOrNull()?.uppercase() ?: "Y",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                    Spacer(Modifier.width(9.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            channel,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                        publishedAt?.takeIf { it > 0L }?.let { timestamp ->
                            Text(
                                java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM)
                                    .format(java.util.Date(timestamp)),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Icon(
                        androidx.compose.material.icons.Icons.Default.PlayArrow,
                        contentDescription = "Play video",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeFeedThumbnail(url: String?) {
    val bitmap by produceState<Bitmap?>(initialValue = url?.let { homeThumbnailCache.get(it) }, key1 = url) {
        if (value == null && !url.isNullOrBlank() &&
            (url.startsWith("https://") || url.startsWith("http://"))) {
            value = withContext(Dispatchers.IO) {
                runCatching {
                    val connection = URL(url).openConnection() as HttpURLConnection
                    try {
                        connection.connectTimeout = 5_000
                        connection.readTimeout = 7_000
                        connection.instanceFollowRedirects = true
                        connection.setRequestProperty("User-Agent", "Mozilla/5.0")
                        connection.setRequestProperty("Referer", "https://www.youtube.com/")
                        connection.connect()
                        if (connection.responseCode !in 200..299 ||
                            connection.contentLengthLong > 6L * 1024L * 1024L) return@runCatching null
                        val decoded = connection.inputStream.use { BitmapFactory.decodeStream(it) }
                        decoded?.takeIf { it.width >= 160 && it.height >= 90 }?.also {
                            homeThumbnailCache.put(url, it)
                        }
                    } finally {
                        connection.disconnect()
                    }
                }.getOrElse { error ->
                    if (error is CancellationException) throw error
                    null
                }
            }
        }
    }
    Surface(
        modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap!!.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } else {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    androidx.compose.material.icons.Icons.Default.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(44.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun ExploreScreen(
    onSearch: (String) -> Unit,
    onVideo: (Video, List<Video>) -> Unit
) {
    val repository = remember { YouTubeSearchRepository() }
    val scope = rememberCoroutineScope()
    var activeTopic by rememberSaveable { mutableStateOf(discoveryTopics.first()) }
    var videos by remember { mutableStateOf<List<Video>>(emptyList()) }
    var continuation by remember { mutableStateOf<SearchContinuation?>(null) }
    var loading by remember { mutableStateOf(false) }
    var loadingMore by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableIntStateOf(0) }
    var requestGeneration by remember { mutableIntStateOf(0) }

    LaunchedEffect(activeTopic, reloadKey) {
        requestGeneration += 1
        val generation = requestGeneration
        loadingMore = false
        loading = true
        videos = emptyList()
        continuation = null
        error = null
        try {
            val page = repository.searchVideos(activeTopic)
            videos = page.videos.distinctBy(Video::id)
            continuation = page.continuation
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            error = failure.localizedMessage?.takeIf(String::isNotBlank)
                ?: "Public results for this topic are temporarily unavailable."
        } finally {
            if (requestGeneration == generation) loading = false
        }
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("Explore", style = MaterialTheme.typography.headlineLarge)
            Text(
                "Browse real public YouTube results by topic. These are search results, not a claimed personalized trending feed.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        item {
            Surface(
                modifier = Modifier.fillMaxWidth().clickable { onSearch("") },
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Search, contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(12.dp))
                    Text("Search videos and creators",
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item {
            Text("Browse by topic", style = MaterialTheme.typography.titleLarge)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(discoveryTopics) { topic ->
                    FilterChip(
                        selected = activeTopic == topic,
                        onClick = { if (activeTopic != topic) activeTopic = topic },
                        label = { Text(topic) }
                    )
                }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(activeTopic, style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Public video search · newest page first",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(enabled = !loading, onClick = { reloadKey += 1 }) {
                    Text("Refresh")
                }
            }
        }
        if (loading) {
            item {
                Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
        }
        error?.let { message ->
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(message, color = MaterialTheme.colorScheme.error)
                    OutlinedButton(enabled = !loading, onClick = { reloadKey += 1 }) {
                        Text("Try again")
                    }
                }
            }
        }
        if (!loading && error == null && videos.isEmpty()) {
            item {
                Text(
                    "No public videos were returned for this topic.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        items(videos, key = { "explore:${it.id}" }) { video ->
            HomeFeedRow(
                title = video.title,
                channel = video.channelName ?: "YouTube creator",
                thumbnailUrl = video.thumbnailUrl,
                publishedAt = video.publishedAtEpochMs,
                onClick = { onVideo(video, videos) }
            )
        }
        if (continuation != null && !loading && error == null) {
            item {
                Button(
                    enabled = !loadingMore,
                    onClick = {
                        val next = continuation ?: return@Button
                        val topic = activeTopic
                        val generation = requestGeneration
                        scope.launch {
                            loadingMore = true
                            error = null
                            try {
                                val page = repository.searchVideos(topic, next)
                                if (requestGeneration == generation && activeTopic == topic) {
                                    videos = (videos + page.videos).distinctBy(Video::id)
                                    continuation = page.continuation
                                }
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (failure: Exception) {
                                if (requestGeneration == generation) {
                                    error = failure.localizedMessage?.takeIf(String::isNotBlank)
                                        ?: "Could not load more public results."
                                }
                            } finally {
                                if (requestGeneration == generation) loadingMore = false
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (loadingMore) CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp
                    ) else Text("Load more")
                }
            }
        }
    }
}

@Composable
fun SubscriptionsScreen(database: VidXtubeDatabase, onVideo: (Video, List<Video>) -> Unit) {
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
                                    runCatching {
                                        dao.cacheFeed(videos.map { video ->
                                            FeedItemEntity(video.id, subscription.channelId, video.title,
                                                video.thumbnailUrl, video.publishedAtEpochMs, video.url)
                                        })
                                    }.onSuccess {
                                        updated += videos.size
                                    }.onFailure {
                                        failures += "${subscription.channelName}: ${it.message ?: "cache unavailable"}"
                                    }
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
            val orderedFeed = feed.map { row ->
                Video(row.videoId, row.title, row.channelId, channelNames[row.channelId],
                    row.thumbnailUrl, null, row.publishedAt, null, row.videoUrl)
            }
            items(feed, key = { "feed:${it.videoId}" }) { item ->
                Column(Modifier.fillMaxWidth().clickable {
                    val selected = orderedFeed.firstOrNull { it.id == item.videoId } ?: return@clickable
                    onVideo(selected, orderedFeed)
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
fun LibraryScreen(database: VidXtubeDatabase, onVideo: (Video, List<Video>) -> Unit) {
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
                            val ordered = saved.map { row ->
                                Video(row.videoId, row.title, null, null, null, null, url = row.videoUrl)
                            }
                            ordered.firstOrNull { it.id == item.videoId }?.let { onVideo(it, ordered) }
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
                            val ordered = history.map { row ->
                                Video(row.videoId, row.title, null, row.channelName, row.thumbnailUrl,
                                    row.durationMs?.div(1000L), url = "https://www.youtube.com/watch?v=${row.videoId}")
                            }
                            ordered.firstOrNull { it.id == item.videoId }?.let { onVideo(it, ordered) }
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
                                val ordered = playlistVideos.map { row ->
                                    Video(row.videoId, row.title, null, row.channelName, row.thumbnailUrl,
                                        row.durationSeconds, url = row.videoUrl.ifBlank {
                                            "https://www.youtube.com/watch?v=${row.videoId}"
                                        })
                                }
                                ordered.firstOrNull { it.id == item.videoId }?.let { onVideo(it, ordered) }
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
