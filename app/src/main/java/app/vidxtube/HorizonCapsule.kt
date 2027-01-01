package app.vidxtube

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.media3.common.Player
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.sin

/**
 * Shared VidxLY/Swarlyx playback capsule. It observes and controls the existing
 * Media3 session; it never creates a player or a second playback owner.
 */
@Composable
internal fun HorizonCapsule(
    player: Player,
    title: String,
    subtitle: String,
    organLabel: String,
    accent: Color,
    onExpand: () -> Unit,
    onSearch: (String) -> Unit,
    onMorph: (Offset) -> Unit,
    onClose: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val screenHeightPx = with(LocalDensity.current) { LocalConfiguration.current.screenHeightDp.dp.toPx() }
    var positionMs by remember(player) { mutableLongStateOf(player.currentPosition.coerceAtLeast(0L)) }
    var durationMs by remember(player) { mutableLongStateOf(player.duration.coerceAtLeast(0L)) }
    var playbackActive by remember(player) { mutableStateOf(player.isPlaying) }
    var dragDistance by remember(player) { mutableFloatStateOf(0f) }
    var verticalDistance by remember(player) { mutableFloatStateOf(0f) }
    var expandRequested by remember(player) { mutableStateOf(false) }
    val expansionProgress = remember(player) { Animatable(0f) }

    LaunchedEffect(expandRequested) {
        if (expandRequested) {
            // Frame-clock spring is refreshed naturally on 60/90/120 Hz displays.
            expansionProgress.animateTo(1f, spring(dampingRatio = 0.84f, stiffness = 1_350f))
            onExpand()
        }
    }

    LaunchedEffect(player) {
        while (true) {
            positionMs = player.currentPosition.coerceAtLeast(0L)
            durationMs = player.duration.coerceAtLeast(0L)
            playbackActive = player.isPlaying
            delay(250L)
        }
    }

    Surface(
        modifier = modifier.fillMaxWidth()
            .animateContentSize(spring(dampingRatio = 0.72f, stiffness = 420f))
            .graphicsLayer {
            val progress = expansionProgress.value
            scaleX = 1f + progress * 0.018f
            val fullHeightScale = (screenHeightPx / size.height.coerceAtLeast(1f)).coerceAtLeast(1f)
            scaleY = 1f + (fullHeightScale - 1f) * progress
            transformOrigin = TransformOrigin(0.5f, 1f)
            alpha = 1f - progress * 0.035f
        },
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(28.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)),
        shadowElevation = 16.dp,
        tonalElevation = 8.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(player, durationMs, positionMs) {
                    detectDragGestures(
                        onDragStart = { _ ->
                            dragDistance = 0f
                            verticalDistance = 0f
                        },
                        onDrag = { change, amount ->
                            change.consume()
                            dragDistance += amount.x
                            verticalDistance += amount.y
                        },
                        onDragEnd = {
                            if (HorizonCapsuleGesturePolicy.shouldExpand(verticalDistance)) {
                                expandRequested = true
                            } else {
                                HorizonCapsuleGesturePolicy.seekTarget(
                                    positionMs = positionMs,
                                    durationMs = durationMs,
                                    horizontalDistancePx = dragDistance,
                                    widthPx = size.width.toFloat()
                                )?.let { target -> player.seekTo(target) }
                            }
                            dragDistance = 0f
                            verticalDistance = 0f
                        },
                        onDragCancel = {
                            dragDistance = 0f
                            verticalDistance = 0f
                        }
                    )
                }
                .padding(start = 8.dp, end = 8.dp, top = 7.dp, bottom = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            IconButton(onClick = { onSearch(title.trim()) }, modifier = Modifier.size(42.dp)) {
                Icon(Icons.Default.Search, contentDescription = if (organLabel == "VIDXLY") "Search videos" else "Search songs and lyrics", tint = accent)
            }
            val orbitTransition = rememberInfiniteTransition(label = "morph-orbit")
            val orbitRotation by orbitTransition.animateFloat(
                initialValue = 0f,
                targetValue = 360f,
                animationSpec = infiniteRepeatable(animation = tween(2_400, easing = LinearEasing)),
                label = "morph-orbit-rotation"
            )
            var morphCenter by remember { mutableStateOf(Offset.Zero) }
            Box(
                modifier = Modifier.size(42.dp).onGloballyPositioned { coordinates ->
                    val origin = coordinates.positionInRoot()
                    morphCenter = Offset(origin.x + coordinates.size.width / 2f, origin.y + coordinates.size.height / 2f)
                },
                contentAlignment = Alignment.Center
            ) {
                Canvas(Modifier.size(42.dp)) {
                    drawCircle(
                        color = accent.copy(alpha = 0.24f),
                        style = Stroke(width = 1.dp.toPx())
                    )
                    drawArc(
                        color = accent.copy(alpha = 0.92f),
                        startAngle = orbitRotation,
                        sweepAngle = 92f,
                        useCenter = false,
                        style = Stroke(width = 1.8.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
                    )
                    drawArc(
                        color = accent.copy(alpha = 0.42f),
                        startAngle = -orbitRotation * 0.7f,
                        sweepAngle = 54f,
                        useCenter = false,
                        style = Stroke(width = 1.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
                    )
                }
                Surface(
                    modifier = Modifier.size(30.dp),
                    color = accent.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(50)
                ) {
                    IconButton(onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onMorph(morphCenter)
                    }) {
                        Text("M", color = accent, fontWeight = FontWeight.Black, fontSize = 16.sp)
                    }
                }
            }
            Column(
                modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(organLabel, color = accent, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                Text(title.ifBlank { "Nothing playing" }, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp,
                    modifier = Modifier.pointerInput(Unit) { detectTapGestures(onTap = { onExpand() }) })
                Text(subtitle.ifBlank { "Horizon Capsule · swipe to scrub" }, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 10.sp)
            }
            // Dedicated right wing: a compact playback-reactive micro waveform.
            Canvas(Modifier.size(width = 42.dp, height = 26.dp)) {
                val bars = 9
                val step = size.width / bars
                val phase = if (playbackActive) positionMs / 170f else 0f
                val progress = if (durationMs > 0L) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
                repeat(bars) { index ->
                    val envelope = 0.22f + abs(sin(index * 0.72f + phase)) * 0.72f
                    val barHeight = size.height * envelope * if (playbackActive) 1f else 0.55f
                    val x = step * index + step * 0.5f
                    drawLine(
                        color = accent.copy(alpha = if (index.toFloat() / bars <= progress) 0.95f else 0.28f),
                        start = androidx.compose.ui.geometry.Offset(x, (size.height - barHeight) / 2f),
                        end = androidx.compose.ui.geometry.Offset(x, (size.height + barHeight) / 2f),
                        strokeWidth = 1.5.dp.toPx(),
                        cap = androidx.compose.ui.graphics.StrokeCap.Round
                    )
                }
            }
            IconButton(onClick = { if (player.isPlaying) player.pause() else player.play() }, modifier = Modifier.size(42.dp)) {
                Icon(if (player.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = if (player.isPlaying) "Pause playback" else "Resume playback", tint = accent)
            }
            if (onClose != null) {
                IconButton(onClick = onClose, modifier = Modifier.size(34.dp)) {
                    Text("×", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Light)
                }
            }
        }
    }
}
