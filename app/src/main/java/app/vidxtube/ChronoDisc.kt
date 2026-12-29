package app.vidxtube

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import android.view.HapticFeedbackConstants
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/** Rotation-vector tilt and a true 360-degree, position-synchronised waveform scrub ring. */
@Composable
internal fun ChronoDisc(
    artworkUrl: String?,
    positionMs: Long,
    durationMs: Long,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = LocalView.current
    val accent = MaterialTheme.colorScheme.secondary
    val spectrumFrame by app.vidxtube.core.player.PcmSpectrumBus.frame.collectAsState()
    var tiltX by remember { mutableFloatStateOf(0f) }
    var tiltY by remember { mutableFloatStateOf(0f) }
    var dragProgress by remember { mutableFloatStateOf(-1f) }
    val sensorManager = remember(context) { context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager }
    DisposableEffect(sensorManager) {
        val sensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val listener = object : SensorEventListener {
            private val matrix = FloatArray(9)
            private val orientation = FloatArray(3)
            override fun onSensorChanged(event: SensorEvent) {
                SensorManager.getRotationMatrixFromVector(matrix, event.values)
                SensorManager.getOrientation(matrix, orientation)
                tiltX = (orientation[2] / 0.65f).coerceIn(-1f, 1f)
                tiltY = (orientation[1] / 0.65f).coerceIn(-1f, 1f)
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        if (sensor != null) sensorManager?.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        onDispose { sensorManager?.unregisterListener(listener) }
    }

    val safeDuration = durationMs.coerceAtLeast(0L)
    val progress = if (dragProgress >= 0f) dragProgress else ChronoDiscPolicy.progress(positionMs, safeDuration)
    Box(
        modifier = modifier.size(272.dp).graphicsLayer {
            // Apply the live rotation-vector attitude to the complete vinyl assembly,
            // not just its specular highlight, so the artwork and etched ring share depth.
            rotationX = tiltY * 8f
            rotationY = tiltX * 8f
            cameraDistance = 24f * density
        },
        contentAlignment = Alignment.Center
    ) {
        // Keep every visual layer inside the circular record. The former full-size
        // Nebula shader was a square panel behind the artwork, which made the
        // entire tilted assembly look like a rotating album-cover tile.
        Box(
            Modifier.size(174.dp)
                .clip(CircleShape)
                .graphicsLayer {
                    // Spin only the circular vinyl face; the outer seek ring stays fixed.
                    rotationZ = ((positionMs.coerceAtLeast(0L) % 5_000L) * 0.072f)
                },
            contentAlignment = Alignment.Center
        ) {
            FluidNebula(Modifier.size(174.dp).clip(CircleShape))
            AudioArtwork(artworkUrl, Modifier.size(174.dp).clip(CircleShape))
            Canvas(Modifier.size(174.dp)) {
                drawCircle(Color.White.copy(alpha = 0.10f), style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
                drawCircle(Color.White.copy(alpha = 0.10f), radius = size.minDimension * 0.43f,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
                drawCircle(Color.White.copy(alpha = 0.15f), radius = size.minDimension * 0.48f,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
            }
        }
        Canvas(
            Modifier.size(272.dp).pointerInput(safeDuration) {
                var lastHapticBucket = Long.MIN_VALUE
                var lastPoint = androidx.compose.ui.geometry.Offset.Zero
                val velocityTracker = VelocityTracker()
                fun seekAt(point: androidx.compose.ui.geometry.Offset, inertialDegrees: Float = 0f) {
                    if (safeDuration <= 0L) return
                    val dx = point.x - size.width / 2f
                    val dy = point.y - size.height / 2f
                    lastPoint = point
                    val angle = atan2(dy, dx) * 180f / PI.toFloat() + 90f + inertialDegrees
                    val target = ChronoDiscPolicy.targetMs(angle, safeDuration) ?: return
                    val fraction = ChronoDiscPolicy.progress(target, safeDuration)
                    dragProgress = fraction
                    onSeek(target)
                    val hapticBucket = target / 2_000L
                    if (hapticBucket != lastHapticBucket) {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        lastHapticBucket = hapticBucket
                    }
                }
                detectDragGestures(
                    onDragStart = { point ->
                        velocityTracker.resetTracking()
                        seekAt(point)
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        velocityTracker.addPosition(change.uptimeMillis, change.position)
                        seekAt(change.position)
                    },
                    onDragEnd = {
                        val velocity = velocityTracker.calculateVelocity()
                        val dx = lastPoint.x - size.width / 2f
                        val dy = lastPoint.y - size.height / 2f
                        val radiusSquared = (dx * dx + dy * dy).coerceAtLeast(1f)
                        val angularVelocity = (dx * velocity.y - dy * velocity.x) / radiusSquared
                        val inertialDegrees = (angularVelocity * 180f / PI.toFloat() * 0.12f).coerceIn(-20f, 20f)
                        if (inertialDegrees != 0f) seekAt(lastPoint, inertialDegrees)
                        dragProgress = -1f
                    },
                    onDragCancel = { dragProgress = -1f }
                )
            }
        ) {
            val center = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height / 2f)
            val radius = size.minDimension * 0.455f
            val count = 96
            repeat(count) { index ->
                val angle = index * (2f * PI.toFloat() / count)
                val spectral = spectrumFrame.bands.getOrElse(index * spectrumFrame.bands.size / count) { 0f }
                val envelope = 0.16f + spectral * 0.84f
                val inner = radius - (3.dp.toPx() + envelope * 11.dp.toPx())
                val outer = radius
                val done = index.toFloat() / count <= progress
                val x1 = center.x + cos(angle) * inner
                val y1 = center.y + sin(angle) * inner
                val x2 = center.x + cos(angle) * outer
                val y2 = center.y + sin(angle) * outer
                drawLine(
                    color = if (done) accent else Color(0xFF8E78A8).copy(alpha = 0.42f),
                    start = androidx.compose.ui.geometry.Offset(x1, y1),
                    end = androidx.compose.ui.geometry.Offset(x2, y2),
                    strokeWidth = if (index % 4 == 0) 2.dp.toPx() else 1.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
            drawArc(
                color = Color(0xFFE9C77A).copy(alpha = 0.95f),
                startAngle = -90f,
                sweepAngle = progress * 360f,
                useCenter = false,
                style = androidx.compose.ui.graphics.drawscope.Stroke(2.5.dp.toPx(), cap = StrokeCap.Round)
            )
        }
        // Subtle specular highlight shifts opposite to device tilt, creating parallax.
        Canvas(Modifier.size(174.dp)) {
            val cx = size.width * (0.34f - tiltX * 0.055f)
            val cy = size.height * (0.24f + tiltY * 0.055f)
            drawCircle(Color.White.copy(alpha = 0.14f), radius = size.minDimension * 0.18f,
                center = androidx.compose.ui.geometry.Offset(cx, cy))
        }
    }
}
