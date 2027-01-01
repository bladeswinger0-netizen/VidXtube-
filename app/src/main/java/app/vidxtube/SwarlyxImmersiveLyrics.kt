package app.vidxtube
import android.graphics.BitmapFactory
import java.net.URL
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.produceState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.vidxtube.core.network.LyricsDocument
import app.vidxtube.core.network.LyricsTimeline
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

/** Full-screen Swarlyx karaoke UI driven by the shared Media3 playback clock. */
@Composable
internal fun SwarlyxImmersiveLyricsDialog(
    trackId: String,
    title: String,
    artist: String,
    artworkUrl: String?,
    document: LyricsDocument?,
    positionMs: Long,
    durationMs: Long,
    isPlaying: Boolean,
    loading: Boolean,
    error: String?,
    initialOffsetMs: Long,
    romanizationEnabled: Boolean,
    onRomanizationChange: (Boolean) -> Unit,
    onSeekTo: (Long) -> Unit,
    onTogglePlayback: () -> Unit,
    onOffsetChange: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    val listState = rememberLazyListState()
    val uriHandler = LocalUriHandler.current
    val romanizedLines = remember(document, romanizationEnabled) {
        if (romanizationEnabled) document?.lines?.map { SwarlyxRomanizer.romanize(it.text) }.orEmpty()
        else emptyList()
    }
    var playheadMs by remember(trackId) { mutableLongStateOf(positionMs.coerceAtLeast(0L)) }
    var userOffsetMs by rememberSaveable(trackId) { mutableLongStateOf(initialOffsetMs.coerceIn(-500L, 500L)) }
    LaunchedEffect(trackId, initialOffsetMs) {
        userOffsetMs = initialOffsetMs.coerceIn(-500L, 500L)
    }
    LaunchedEffect(positionMs, trackId) { playheadMs = positionMs.coerceAtLeast(0L) }
    // Interpolate locally between looper-safe StateFlow snapshots.
    LaunchedEffect(isPlaying, trackId) {
        if (!isPlaying) {
            playheadMs = positionMs.coerceAtLeast(0L)
            return@LaunchedEffect
        }
        var lastFrameNanos = withFrameNanos { it }
        while (true) {
            withFrameNanos { nowNanos ->
                val deltaMs = (nowNanos - lastFrameNanos) / 1_000_000L
                lastFrameNanos = nowNanos
                if (deltaMs in 1L..250L) {
                    playheadMs = (playheadMs + deltaMs)
                        .let { if (durationMs > 0L) it.coerceAtMost(durationMs) else it }
                }
            }
        }
    }
    var userIsScrolling by remember { mutableStateOf(false) }

    val effectivePositionMs = (playheadMs - userOffsetMs).coerceAtLeast(0L)
    val activeIndex by remember(document, effectivePositionMs) {
        derivedStateOf {
            document?.let { LyricsTimeline.activeLineIndex(it.lines, effectivePositionMs) } ?: -1
        }
    }

    // Let listeners inspect another section without fighting automatic centering.
    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress) {
            userIsScrolling = true
        } else if (userIsScrolling) {
            delay(3_000L)
            userIsScrolling = false
        }
    }
    LaunchedEffect(activeIndex, userIsScrolling, document) {
        if (activeIndex >= 0 && !userIsScrolling && document != null) {
            val viewportHeight = listState.layoutInfo.viewportSize.height
            if (viewportHeight > 0) {
                listState.animateScrollToItem(activeIndex, scrollOffset = -(viewportHeight / 3))
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    listOf(Color(0xFF241632), Color(0xFF100D19), Color(0xFF08070D))
                )
            )
        ) {
            SwarlyxAmbientMesh(artworkUrl, Modifier.fillMaxSize())
            Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 18.dp)) {
                Column(Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("SWARLYX · LYRICS", color = Color(0xFFE9C77A),
                                style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            Text(title, color = Color.White, style = MaterialTheme.typography.titleLarge, maxLines = 1)
                            Text(artist, color = Color(0xFFB9AEC8), style = MaterialTheme.typography.bodySmall, maxLines = 1)
                        }
                        TextButton(onClick = onDismiss) {
                            Text("DONE", color = Color(0xFFE9C77A), fontWeight = FontWeight.Bold)
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (document?.provider?.startsWith("Better Lyrics") == true) {
                            TextButton(onClick = { uriHandler.openUri("https://github.com/better-lyrics/better-lyrics") }) {
                                Text("CREDIT", color = Color(0xFFE9C77A), fontWeight = FontWeight.Bold)
                            }
                        }
                        if (document?.provider == "Unison") {
                            TextButton(onClick = { uriHandler.openUri("https://unison.betterlyrics.org/song/$trackId") }) {
                                Text("LYRICS FROM UNISON", color = Color(0xFFE9C77A), fontWeight = FontWeight.Bold)
                            }
                        }
                        if (document?.provider == "Unison" && !document.submitterName.isNullOrBlank() && !document.submitterKeyId.isNullOrBlank()) {
                            TextButton(onClick = { uriHandler.openUri("https://unison.betterlyrics.org/curator/${document.submitterKeyId}") }) {
                                Text("SUBMITTED BY ${document.submitterName}", color = Color(0xFFE9C77A), fontWeight = FontWeight.Bold)
                            }
                        }
                        TextButton(onClick = { onRomanizationChange(!romanizationEnabled) }) {
                            Text(if (romanizationEnabled) "ROMANIZED" else "ROMANIZE",
                                color = Color(0xFFE9C77A), fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                val subtitleText = buildString {
                    append(if (document?.isSynced == true) "SYNCED LYRICS" else "UNSYNCED TEXT")
                    document?.provider?.takeIf { it.isNotBlank() }?.let { append(" · ").append(it) }
                    document?.submitterName?.takeIf { it.isNotBlank() }?.let {
                        append(" · Synced by ").append(it)
                    }
                    if (document == null) {
                        if (loading) { clear(); append("FINDING LYRICS") }
                        else if (error != null) { clear(); append("LYRICS UNAVAILABLE") }
                        else { clear(); append("LYRICS") }
                    }
                }
                Text(
                    subtitleText,
                    color = Color(0xFF8F879E), style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold
                )
                when {
                    document == null && loading -> {
                        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Text("Finding lyrics while your music plays…", color = Color(0xFFB9AEC8))
                        }
                    }
                    document == null -> {
                        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Text(error ?: "Lyrics aren't available for this track yet.",
                                color = Color(0xFFB9AEC8), style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                    else -> {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.weight(1f).fillMaxWidth().liquidLyricsVignette(),
                            contentPadding = PaddingValues(vertical = 150.dp),
                            verticalArrangement = Arrangement.spacedBy(18.dp)
                        ) {
                            itemsIndexed(
                                document.lines,
                                key = { index, line -> "${index}_${line.timestampMs ?: -1L}" }
                            ) { index, line ->
                                val isActive = document.isSynced && index == activeIndex
                                val activeScale by animateFloatAsState(
                                    if (isActive) 1.045f else 1f, label = "lyric-line-scale"
                                )
                                val activeAlpha by animateFloatAsState(
                                    if (isActive) 1f else 0.48f, label = "lyric-line-alpha"
                                )
                                val lyric = buildAnnotatedString {
                                    if (line.words.isNotEmpty()) {
                                        line.words.forEachIndexed { wordIndex, word ->
                                            val displayWord = if (
                                                wordIndex < line.words.lastIndex && !word.text.lastOrNull().isWhitespace()
                                            ) "${word.text} " else word.text
                                            val progress = if (word.endTimeMs > word.startTimeMs) {
                                                ((effectivePositionMs - word.startTimeMs).toFloat() /
                                                    (word.endTimeMs - word.startTimeMs).toFloat()).coerceIn(0f, 1f)
                                            } else if (effectivePositionMs >= word.startTimeMs) 1f else 0f
                                            val gold = Color(0xFFFFD36E)
                                            val muted = Color(0xFFB9AEC8).copy(alpha = 0.58f)
                                            val fill = if (isActive) {
                                                when {
                                                    progress <= 0f -> Brush.horizontalGradient(listOf(muted, muted))
                                                    progress >= 1f -> Brush.horizontalGradient(listOf(gold, gold))
                                                    else -> Brush.horizontalGradient(colorStops = arrayOf(
                                                        0f to gold, progress to gold,
                                                        (progress + 0.002f).coerceAtMost(1f) to muted, 1f to muted
                                                    ))
                                                }
                                            } else Brush.horizontalGradient(listOf(muted, muted))
                                            withStyle(SpanStyle(
                                                brush = fill,
                                                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium
                                            )) { append(displayWord) }
                                        }
                                    } else {
                                        withStyle(SpanStyle(
                                            color = if (isActive) Color.White else Color(0xFFB9AEC8).copy(alpha = 0.62f),
                                            fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.SemiBold
                                        )) { append(line.text) }
                                    }
                                }
                                LiquidLyricRowPhysics(
                                    index = index, activeIndex = activeIndex,
                                    isSynced = document.isSynced, isUserScrolling = userIsScrolling,
                                    modifier = Modifier.fillMaxWidth().clickable(enabled = line.timestampMs != null) {
                                        line.timestampMs?.let { timestamp -> playheadMs = timestamp; onSeekTo(timestamp) }
                                    }.padding(start = 4.dp, end = 18.dp, top = 8.dp, bottom = 8.dp)
                                ) {
                                    Text(
                                        text = lyric,
                                        style = MaterialTheme.typography.headlineSmall.copy(
                                            lineHeight = 34.sp,
                                            fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.SemiBold
                                        )
                                    )
                                    romanizedLines.getOrNull(index)?.let { romanized ->
                                        Text(romanized, color = Color(0xFFB9AEC8),
                                            style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 26.sp))
                                    }
                                    val nextStart = document.lines.getOrNull(index + 1)?.timestampMs
                                    val start = line.timestampMs
                                    if (isActive && start != null && nextStart != null &&
                                        nextStart - start > 5_000L && effectivePositionMs < nextStart) {
                                        InstrumentalBreakVisualizer()
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                AnimatedVisibility(visible = document?.isSynced == true) {
                    Column {
                        Text(
                            "SYNC OFFSET · ${if (userOffsetMs > 0L) "+" else ""}${userOffsetMs} ms",
                            color = Color(0xFFE9C77A), style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Slider(
                            value = userOffsetMs.toFloat(),
                            onValueChange = { value ->
                                userOffsetMs = (value / 50f).roundToInt() * 50L
                                onOffsetChange(userOffsetMs)
                            },
                            valueRange = -500f..500f,
                            steps = 19
                        )
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { userOffsetMs = 0L; onOffsetChange(0L) }, enabled = userOffsetMs != 0L) {
                        Text("RESET SYNC", color = Color(0xFFB9AEC8))
                    }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = onTogglePlayback) {
                        Text(if (isPlaying) "PAUSE" else "PLAY", color = Color(0xFFE9C77A))
                    }
                }
                Text("Tap a timed line to seek · Auto-follow pauses while you scroll",
                    color = Color(0xFF81788F), style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}



private fun Modifier.liquidLyricsVignette(
    topFadeFraction: Float = 0.08f,
    bottomFadeFraction: Float = 0.14f
): Modifier = graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen).drawWithContent {
    drawContent()
    drawRect(
        brush = Brush.verticalGradient(
            colorStops = arrayOf(
                0f to Color.Transparent,
                topFadeFraction.coerceIn(0.01f, 0.49f) to Color.Black,
                (1f - bottomFadeFraction).coerceIn(0.51f, 0.99f) to Color.Black,
                1f to Color.Transparent
            )
        ),
        blendMode = BlendMode.DstIn
    )
}

@Composable
internal fun LiquidLyricRowPhysics(
    index: Int,
    activeIndex: Int,
    isSynced: Boolean,
    isUserScrolling: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val distance = if (isSynced && activeIndex >= 0) index - activeIndex else 0
    val absDistance = kotlin.math.abs(distance)
    val active = isSynced && distance == 0
    val scale by animateFloatAsState(
        if (!isSynced) 1f else if (active) 1.035f else if (absDistance == 1) 0.97f else 0.93f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessLow),
        label = "liquid-row-scale"
    )
    val targetAlpha = when {
        !isSynced -> 0.90f
        active -> 1f
        isUserScrolling -> 0.78f
        absDistance == 1 -> 0.54f
        absDistance == 2 -> 0.32f
        else -> 0.20f
    }
    val alpha by animateFloatAsState(targetAlpha, animationSpec = tween(300, easing = FastOutSlowInEasing), label = "liquid-row-alpha")
    val blurRadius by animateDpAsState(
        if (!isSynced || active || isUserScrolling) 0.dp else if (absDistance == 1) 0.6.dp else 1.8.dp,
        animationSpec = tween(280), label = "liquid-row-blur"
    )
    val wave by animateFloatAsState(
        if (isSynced && distance > 0) distance.coerceAtMost(5) * 6f else 0f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 175f),
        label = "liquid-row-wave"
    )
    Box(modifier.graphicsLayer {
        scaleX = scale
        scaleY = scale
        this.alpha = alpha
        translationY = wave * density
        transformOrigin = TransformOrigin(0f, 0.5f)
    }.blur(blurRadius)) { content() }
}

@Composable
private fun InstrumentalBreakVisualizer() {
    val transition = rememberInfiniteTransition(label = "instrumental-break")
    Row(
        Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 8.dp),
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(3) { index ->
            val scale by transition.animateFloat(
                initialValue = 0.35f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 520, delayMillis = index * 150),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "instrumental-dot-$index"
            )
            Box(
                Modifier.padding(horizontal = 5.dp).size(7.dp)
                    .graphicsLayer { scaleX = scale; scaleY = scale }
                    .background(Color(0xFFFFD36E), CircleShape)
            )
        }
    }
}

/** Small, bounded album-art sampling keeps the ambient mesh native and dependency-free. */
@Composable
private fun SwarlyxAmbientMesh(artworkUrl: String?, modifier: Modifier = Modifier) {
    val fallback = remember {
        listOf(Color(0xFF3A245B), Color(0xFF211A48), Color(0xFF4A233F))
    }
    val colors by produceState(initialValue = fallback, key1 = artworkUrl) {
        value = sampleSwarlyxArtworkColors(artworkUrl) ?: fallback
    }
    val transition = rememberInfiniteTransition(label = "swarlyx-mesh-drift")
    val drift by transition.animateFloat(
        initialValue = -110f, targetValue = 110f,
        animationSpec = infiniteRepeatable(tween(18_000), RepeatMode.Reverse),
        label = "swarlyx-mesh-drift-value"
    )
    Box(
        modifier.background(
            Brush.linearGradient(
                colors = colors.map { it.copy(alpha = 0.42f) },
                start = Offset(drift, 0f),
                end = Offset(900f + drift, 1_500f)
            )
        )
    )
}

private suspend fun sampleSwarlyxArtworkColors(url: String?): List<Color>? =
    withContext(Dispatchers.IO) {
        if (url.isNullOrBlank() || !url.startsWith("https://")) return@withContext null
        var connection: java.net.HttpURLConnection? = null
        try {
            connection = (URL(url).openConnection() as java.net.HttpURLConnection).apply {
                connectTimeout = 3_000
                readTimeout = 4_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "Swarlyx/1.3 Android")
            }
            if (connection.responseCode !in 200..299 ||
                connection.contentLengthLong > 4L * 1024L * 1024L) return@withContext null
            val bitmap = connection.inputStream.use { input ->
                BitmapFactory.decodeStream(input)
            } ?: return@withContext null
            try {
                val buckets = mutableMapOf<Int, Int>()
                val stepX = (bitmap.width / 8).coerceAtLeast(1)
                val stepY = (bitmap.height / 8).coerceAtLeast(1)
                for (y in 0 until bitmap.height step stepY) {
                    for (x in 0 until bitmap.width step stepX) {
                        val pixel = bitmap.getPixel(x, y)
                        val r = (android.graphics.Color.red(pixel) / 32) * 32
                        val g = (android.graphics.Color.green(pixel) / 32) * 32
                        val b = (android.graphics.Color.blue(pixel) / 32) * 32
                        val key = android.graphics.Color.rgb(r, g, b)
                        buckets[key] = (buckets[key] ?: 0) + 1
                    }
                }
                buckets.entries.sortedByDescending { it.value }.take(3)
                    .map { swatch ->
                        Color(
                            red = android.graphics.Color.red(swatch.key) / 255f,
                            green = android.graphics.Color.green(swatch.key) / 255f,
                            blue = android.graphics.Color.blue(swatch.key) / 255f
                        ).copy(alpha = 0.72f)
                    }.takeIf { it.size == 3 }
            } finally {
                bitmap.recycle()
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        } finally {
            connection?.disconnect()
        }
    }
