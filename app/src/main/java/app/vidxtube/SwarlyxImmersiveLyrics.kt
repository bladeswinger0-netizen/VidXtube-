package app.vidxtube

import android.content.Context
import android.graphics.RuntimeShader
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.ui.graphics.ShaderBrush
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.vidxtube.core.network.LyricsDocument
import app.vidxtube.core.network.LyricsTimeline
import app.vidxtube.swarlyx.lyrics.ChaquopyLyricsClient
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
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val tilt by rememberGyroscopeTilt()
    val romanizer = remember(context) { ChaquopyLyricsClient(context) }
    val romanizedLines by produceState<List<String?>>(
        initialValue = emptyList(),
        key1 = document,
        key2 = romanizationEnabled,
        key3 = romanizer
    ) {
        if (!romanizationEnabled || document == null) {
            value = emptyList()
        } else {
            val sourceLines = document.lines.map { it.text }
            val pythonLines = romanizer.romanizeLines(sourceLines)
            value = sourceLines.mapIndexed { index, line ->
                pythonLines.getOrNull(index).orEmpty().takeIf { it.isNotBlank() }
                    ?: SwarlyxRomanizer.romanize(line).orEmpty().takeIf { it.isNotBlank() && it != line }
            }
        }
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
    LaunchedEffect(activeIndex, trackId, document?.isSynced) {
        if (activeIndex >= 0 && document?.isSynced == true) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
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
            SwarlyxAmbientMesh(artworkUrl, isPlaying, Modifier.fillMaxSize())
            Column(
                Modifier.fillMaxSize().graphicsLayer {
                    rotationX = -tilt.y * 2.2f
                    rotationY = tilt.x * 2.2f
                    translationX = tilt.x * 10f
                    translationY = tilt.y * 10f
                    cameraDistance = 18f * density
                }.padding(horizontal = 24.dp, vertical = 18.dp)
            ) {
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
                        BoxWithConstraints(
                            modifier = Modifier.weight(1f).fillMaxWidth()
                        ) {
                            val viewportHeightPx = constraints.maxHeight
                            val halfViewportDp = maxHeight / 2
                            LaunchedEffect(activeIndex, userIsScrolling, document, viewportHeightPx) {
                                if (activeIndex >= 0 && !userIsScrolling && document?.isSynced == true) {
                                    val activeItemHeightPx = listState.layoutInfo.visibleItemsInfo
                                        .firstOrNull { it.index == activeIndex }
                                        ?.size ?: 110
                                    val centerOffset = -(viewportHeightPx / 2) + (activeItemHeightPx / 2)
                                    listState.animateScrollToItem(
                                        index = activeIndex,
                                        scrollOffset = centerOffset
                                    )
                                }
                            }
                            LazyColumn(
                                state = listState,
                                modifier = Modifier.fillMaxSize().liquidLyricsVignette(),
                                contentPadding = PaddingValues(
                                    top = (halfViewportDp - 40.dp).coerceAtLeast(0.dp),
                                    bottom = (halfViewportDp - 40.dp).coerceAtLeast(0.dp)
                                ),
                                verticalArrangement = Arrangement.spacedBy(22.dp)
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
                                val nextStart = document.lines.getOrNull(index + 1)?.timestampMs
                                val lineStart = line.timestampMs
                                // Prefer provider-supplied word cues. For line-timed lyrics only,
                                // estimate word windows inside this line's real timestamp interval.
                                // This is a visual estimate, never represented as provider word sync.
                                val wordSegments: List<Triple<String, Long, Long>> = if (line.words.isNotEmpty()) {
                                    line.words.mapNotNull { word ->
                                        val startMs = word.startTimeMs
                                        val endMs = word.endTimeMs
                                        if (startMs != null && endMs != null) Triple(word.text, startMs, endMs) else null
                                    }
                                } else {
                                    val startMs: Long = lineStart ?: -1L
                                    val endMs: Long = nextStart?.takeIf { it > startMs }
                                        ?: (startMs + 3_500L)
                                    if (startMs >= 0L) {
                                        val matches = Regex("\\S+").findAll(line.text).toList()
                                        val totalWeight = matches.sumOf { it.value.codePointCount(0, it.value.length).coerceAtLeast(1) }
                                        var cursor = startMs
                                        matches.mapIndexed { wordIndex, match ->
                                            val weight = match.value.codePointCount(0, match.value.length).coerceAtLeast(1)
                                            val segmentStart: Long = cursor
                                            val segmentEnd: Long = if (wordIndex == matches.lastIndex) endMs else
                                                (segmentStart + ((endMs - startMs) * weight / totalWeight)).coerceAtMost(endMs)
                                            cursor = segmentEnd
                                            Triple(match.value, segmentStart, segmentEnd.coerceAtLeast(segmentStart + 1L))
                                        }
                                    } else emptyList()
                                }
                                val lyric = buildAnnotatedString {
                                    if (wordSegments.isNotEmpty()) {
                                        var previousEnd = 0
                                        wordSegments.forEach { (wordText, wordStart, wordEnd) ->
                                            // Preserve the original spacing and punctuation exactly.
                                            val searchFrom = previousEnd.coerceAtMost(line.text.length)
                                            val found = line.text.indexOf(wordText, searchFrom)
                                            if (found > previousEnd) {
                                                append(line.text.substring(previousEnd, found))
                                                previousEnd = found + wordText.length
                                            } else if (found == previousEnd) {
                                                val punctuation = wordText.firstOrNull()?.let {
                                                    it in setOf(',', '.', '!', '?', ':', ';', ')', ']', '}', '।', '،', '؟')
                                                } == true
                                                if (wordSegments.isNotEmpty() && !punctuation && previousEnd > 0) {
                                                    append(" ")
                                                }
                                                previousEnd = found + wordText.length
                                            } else if (previousEnd > 0) {
                                                append(" ")
                                            }
                                            val progress = if (wordEnd > wordStart) {
                                                ((effectivePositionMs - wordStart).toFloat() /
                                                    (wordEnd - wordStart).toFloat()).coerceIn(0f, 1f)
                                            } else if (effectivePositionMs >= wordStart) 1f else 0f
                                            val gold = Color(0xFFFFD36E)
                                            val bloom = Color(0xFFFFF6D6)
                                            val muted = Color(0xFFB9AEC8).copy(alpha = 0.50f)
                                            val wordColor = when {
                                                !isActive -> muted
                                                progress <= 0f -> muted
                                                progress < 1f -> androidx.compose.ui.graphics.lerp(bloom, gold, progress)
                                                else -> gold
                                            }
                                            withStyle(SpanStyle(
                                                color = wordColor,
                                                fontWeight = when {
                                                    !isActive -> FontWeight.Medium
                                                    progress in 0.01f..0.99f -> FontWeight.Black
                                                    progress >= 1f -> FontWeight.Bold
                                                    else -> FontWeight.SemiBold
                                                }
                                            )) { append(wordText) }
                                        }
                                        if (previousEnd < line.text.length) append(line.text.substring(previousEnd))
                                    } else {
                                        withStyle(SpanStyle(
                                            color = if (isActive) Color(0xFFFFD36E) else Color(0xFFB9AEC8).copy(alpha = 0.50f),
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
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
        if (!isSynced) 1f else if (active) 1.06f else 0.94f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessLow),
        label = "liquid-row-scale"
    )
    val targetAlpha = when {
        !isSynced -> 0.90f
        active -> 1f
        isUserScrolling -> 0.80f
        absDistance == 1 -> 0.42f
        else -> 0.22f
    }
    val alpha by animateFloatAsState(targetAlpha, animationSpec = tween(320, easing = FastOutSlowInEasing), label = "liquid-row-alpha")
    val blurRadius by animateDpAsState(
        when {
            !isSynced || active || isUserScrolling -> 0.dp
            absDistance == 1 -> 3.2.dp
            else -> 6.dp
        },
        animationSpec = tween(durationMillis = 300), label = "liquidBlur"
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
    }.blur(blurRadius)) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            content()
        }
    }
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

@androidx.annotation.RequiresApi(33)
private const val SWARLYX_LIQUID_AURORA_SHADER = """
    uniform float2 iResolution;
    uniform float iTime;
    uniform float3 uColor1;
    uniform float3 uColor2;
    uniform float3 uColor3;
    half4 main(float2 fragCoord) {
        float2 uv = fragCoord / max(iResolution.xy, float2(1.0, 1.0));
        float2 p = uv * 2.0 - 1.0;
        p.x *= iResolution.x / max(iResolution.y, 1.0);
        float t = iTime * 0.45;
        float2 q = float2(
            sin(p.x * 1.8 + t) + cos(p.y * 1.5 - t * 0.8),
            cos(p.x * 1.4 - t * 0.7) + sin(p.y * 1.9 + t)
        );
        float w = sin(length(p + q * 0.35) * 2.6 - t * 1.3);
        float3 base = float3(0.025, 0.012, 0.035);
        float3 col = mix(base, uColor1, smoothstep(-0.8, 0.7, w));
        col = mix(col, uColor2, smoothstep(-0.3, 0.9, q.x * 0.5));
        col = mix(col, uColor3, smoothstep(0.1, 1.0, q.y * 0.5) * 0.65);
        return half4(col * 0.78, 1.0);
    }
"""

/** Renders at the display's refresh rate (up to 120 Hz), with an API-26 fallback. */
@Composable
private fun QuantumLiquidBackdrop(
    color1: Color, color2: Color, color3: Color,
    isPlaying: Boolean, modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "swarlyx-liquid-time")
    val time by transition.animateFloat(
        initialValue = 0f, targetValue = 62.8318f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (isPlaying) 32_000 else 64_000,
                easing = androidx.compose.animation.core.LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "swarlyx-liquid-shader-time"
    )
    val shader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { RuntimeShader(SWARLYX_LIQUID_AURORA_SHADER) }.getOrNull()
        } else null
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && shader != null) {
        Canvas(modifier.fillMaxSize()) {
            shader.setFloatUniform("iResolution", size.width, size.height)
            shader.setFloatUniform("iTime", time)
            shader.setFloatUniform("uColor1", color1.red, color1.green, color1.blue)
            shader.setFloatUniform("uColor2", color2.red, color2.green, color2.blue)
            shader.setFloatUniform("uColor3", color3.red, color3.green, color3.blue)
            drawRect(brush = ShaderBrush(shader))
        }
    } else {
        Canvas(modifier.fillMaxSize()) {
            drawRect(Color(0xFF0A0509))
            drawCircle(brush = Brush.radialGradient(
                colors = listOf(color1.copy(alpha = 0.48f), Color.Transparent),
                center = Offset(size.width * 0.28f, size.height * 0.28f), radius = size.width * 0.9f
            ))
            drawCircle(brush = Brush.radialGradient(
                colors = listOf(color2.copy(alpha = 0.4f), Color.Transparent),
                center = Offset(size.width * 0.76f, size.height * 0.7f), radius = size.width * 0.86f
            ))
            drawCircle(brush = Brush.radialGradient(
                colors = listOf(color3.copy(alpha = 0.22f), Color.Transparent),
                center = Offset(size.width * 0.54f, size.height * 0.48f), radius = size.width * 0.62f
            ))
        }
    }
}

/** Rotation-vector tilt is smoothed and clamped; no sensor callbacks survive dismissal. */
@Composable
private fun rememberGyroscopeTilt(): androidx.compose.runtime.State<Offset> {
    val context = LocalContext.current
    val tilt = remember { mutableStateOf(Offset.Zero) }
    DisposableEffect(context) {
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = manager?.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
            ?: manager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        if (manager == null || sensor == null) {
            onDispose { }
        } else {
            val matrix = FloatArray(9)
            val orientation = FloatArray(3)
            val listener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    if (event.values.size < 3) return
                    runCatching {
                        SensorManager.getRotationMatrixFromVector(matrix, event.values)
                        SensorManager.getOrientation(matrix, orientation)
                    }.onSuccess {
                        val target = Offset(
                            (orientation[2] / 0.58f).coerceIn(-1f, 1f),
                            (orientation[1] / 0.58f).coerceIn(-1f, 1f)
                        )
                        tilt.value = Offset(
                            tilt.value.x * 0.78f + target.x * 0.22f,
                            tilt.value.y * 0.78f + target.y * 0.22f
                        )
                    }
                }
                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            }
            manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
            onDispose { manager.unregisterListener(listener) }
        }
    }
    return tilt
}

/** Small, bounded album-art sampling supplies the three aurora color stops. */
@Composable
private fun SwarlyxAmbientMesh(artworkUrl: String?, isPlaying: Boolean, modifier: Modifier = Modifier) {
    val fallback = remember {
        listOf(Color(0xFF3A245B), Color(0xFF211A48), Color(0xFF4A233F))
    }
    val colors by produceState(initialValue = fallback, key1 = artworkUrl) {
        value = sampleSwarlyxArtworkColors(artworkUrl) ?: fallback
    }
    QuantumLiquidBackdrop(colors[0], colors[1], colors[2], isPlaying, modifier)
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
