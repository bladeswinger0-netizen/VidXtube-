package app.vidxtube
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.media3.common.Player
import app.vidxtube.core.network.LyricsDocument
import app.vidxtube.core.network.LyricsTimeline
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/** Full-screen Swarlyx karaoke UI driven by the shared Media3 playback clock. */
@Composable
internal fun SwarlyxImmersiveLyricsDialog(
    trackId: String,
    title: String,
    artist: String,
    document: LyricsDocument?,
    player: Player,
    loading: Boolean,
    error: String?,
    initialOffsetMs: Long,
    romanizationEnabled: Boolean,
    onRomanizationChange: (Boolean) -> Unit,
    onOffsetChange: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    val listState = rememberLazyListState()
    val uriHandler = LocalUriHandler.current
    val romanizedLines = remember(document, romanizationEnabled) {
        if (romanizationEnabled) document?.lines?.map { SwarlyxRomanizer.romanize(it.text) }.orEmpty()
        else emptyList()
    }
    var playheadMs by remember(player) { mutableLongStateOf(player.currentPosition.coerceAtLeast(0L)) }
    var isPlaying by remember(player) { mutableStateOf(player.isPlaying) }
    var userOffsetMs by rememberSaveable(trackId) { mutableLongStateOf(initialOffsetMs.coerceIn(-500L, 500L)) }
    LaunchedEffect(trackId, initialOffsetMs) {
        userOffsetMs = initialOffsetMs.coerceIn(-500L, 500L)
    }
    var userIsScrolling by remember { mutableStateOf(false) }

    // 20 Hz clock: no UI ticker or second player is introduced.
    LaunchedEffect(player) {
        while (true) {
            playheadMs = player.currentPosition.coerceAtLeast(0L)
            isPlaying = player.isPlaying
            delay(50L)
        }
    }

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
            delay(2_500L)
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
            Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 18.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("SWARLYX · LYRICS", color = Color(0xFFE9C77A),
                            style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        Text(title, color = Color.White, style = MaterialTheme.typography.titleLarge, maxLines = 1)
                        Text(artist, color = Color(0xFFB9AEC8), style = MaterialTheme.typography.bodySmall, maxLines = 1)
                    }
                    if (document?.provider?.startsWith("Better Lyrics") == true) {
                        TextButton(onClick = { uriHandler.openUri("https://github.com/better-lyrics/better-lyrics") }) {
                            Text("CREDIT", color = Color(0xFFE9C77A), fontWeight = FontWeight.Bold)
                        }
                    }
                    TextButton(onClick = { onRomanizationChange(!romanizationEnabled) }) {
                        Text(if (romanizationEnabled) "ROMANIZED" else "ROMANIZE",
                            color = Color(0xFFE9C77A), fontWeight = FontWeight.Bold)
                    }
                    TextButton(onClick = onDismiss) {
                        Text("DONE", color = Color(0xFFE9C77A), fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    when {
                        loading -> "FINDING LYRICS"
                        document?.isSynced == true -> "LIVE SYNC · ${document.provider}"
                        document != null -> "UNSYNCED TEXT · ${document.provider}"
                        error != null -> "LYRICS UNAVAILABLE"
                        else -> "LYRICS"
                    },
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
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            contentPadding = PaddingValues(vertical = 150.dp),
                            verticalArrangement = Arrangement.spacedBy(18.dp)
                        ) {
                            itemsIndexed(
                                document.lines,
                                key = { index, line -> "${index}_${line.timestampMs ?: -1L}" }
                            ) { index, line ->
                                val isActive = document.isSynced && index == activeIndex
                                val activeWordIndex = LyricsTimeline.activeWordIndex(line, effectivePositionMs)
                                val lyric = buildAnnotatedString {
                                    if (line.words.isNotEmpty()) {
                                        line.words.forEachIndexed { wordIndex, word ->
                                            withStyle(
                                                SpanStyle(
                                                    color = when {
                                                        isActive && wordIndex == activeWordIndex -> Color(0xFFFFD36E)
                                                        isActive -> Color(0xFFFFE6AE)
                                                        else -> Color(0xFFB9AEC8).copy(alpha = 0.58f)
                                                    },
                                                    fontWeight = if (isActive && wordIndex == activeWordIndex) FontWeight.ExtraBold
                                                        else if (isActive) FontWeight.Bold else FontWeight.Medium
                                                )
                                            ) { append(word.text) }
                                        }
                                    } else {
                                        withStyle(
                                            SpanStyle(
                                                color = if (isActive) Color.White else Color(0xFFB9AEC8).copy(alpha = 0.62f),
                                                fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.SemiBold
                                            )
                                        ) { append(line.text) }
                                    }
                                }
                                Column(Modifier.fillMaxWidth().clickable(enabled = line.timestampMs != null) {
                                    line.timestampMs?.let(player::seekTo)
                                }.padding(vertical = 5.dp)) {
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
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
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
                    steps = 19,
                    enabled = document?.isSynced == true
                )
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { userOffsetMs = 0L; onOffsetChange(0L) }, enabled = userOffsetMs != 0L) {
                        Text("RESET SYNC", color = Color(0xFFB9AEC8))
                    }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = { if (isPlaying) player.pause() else player.play() }) {
                        Text(if (isPlaying) "PAUSE" else "PLAY", color = Color(0xFFE9C77A))
                    }
                }
                Text("Tap a timed line to seek · Auto-follow pauses while you scroll",
                    color = Color(0xFF81788F), style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}
