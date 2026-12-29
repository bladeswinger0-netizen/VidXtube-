package app.vidxtube

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.RuntimeShader
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp
import kotlin.math.hypot

/** A crisp tick-then-thud detent, with a waveform fallback on older Android releases. */
internal fun performQuantumMorphHaptic(context: Context) {
    val vibrator = context.getSystemService(Vibrator::class.java) ?: return
    if (!vibrator.hasVibrator()) return
    runCatching {
        if (Build.VERSION.SDK_INT >= 30) {
            vibrator.vibrate(
                VibrationEffect.startComposition()
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.55f)
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_THUD, 0.85f, 38)
                    .compose()
            )
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(VibrationEffect.createWaveform(longArrayOf(0L, 16L, 28L, 34L), intArrayOf(0, 110, 0, 180), -1))
        }
    }
}

/**
 * 350 ms Quantum Morph shockwave. Android 13+ uses the AGSL refraction shader;
 * older supported devices receive a lightweight Canvas ring fallback.
 */
@SuppressLint("NewApi") // RuntimeShader is instantiated and used only behind the API 33 guard.
@Composable
internal fun QuantumMorphOverlay(
    trigger: Int,
    from: InfinityOrgan,
    center: Offset = Offset.Zero,
    onFinished: () -> Unit
) {
    if (trigger == 0) return
    val progress = remember { Animatable(0f) }
    val runtimeShader = remember {
        if (Build.VERSION.SDK_INT >= 33) runCatching { RuntimeShader(MORPH_AGSL) }.getOrNull() else null
    }
    val brush = remember(runtimeShader) { runtimeShader?.let(::ShaderBrush) }

    LaunchedEffect(trigger) {
        progress.snapTo(0f)
        progress.animateTo(1f, animationSpec = tween(durationMillis = 350))
        onFinished()
    }

    val source = if (from == InfinityOrgan.VIDXLY) Color(0xFF06B6D4) else Color(0xFFA855F7)
    val destination = if (from == InfinityOrgan.VIDXLY) Color(0xFFA855F7) else Color(0xFF06B6D4)

    Canvas(Modifier.fillMaxSize()) {
        val p = progress.value.coerceIn(0f, 1f)
        val centerX = if (center == Offset.Zero) size.width * 0.5f else center.x.coerceIn(0f, size.width)
        val centerY = if (center == Offset.Zero) size.height * 0.78f else center.y.coerceIn(0f, size.height)
        val maxRadius = hypot(size.width, size.height) * 1.18f
        if (runtimeShader != null && brush != null) {
            runtimeShader.setFloatUniform("uResolution", size.width, size.height)
            runtimeShader.setFloatUniform("uCenter", centerX, centerY)
            runtimeShader.setFloatUniform("uProgress", p)
            runtimeShader.setFloatUniform("uFrom", source.red, source.green, source.blue, 1f)
            runtimeShader.setFloatUniform("uTo", destination.red, destination.green, destination.blue, 1f)
            drawRect(brush = brush)
        } else {
            val radius = maxRadius * p
            val alpha = (1f - p).coerceIn(0f, 1f)
            drawCircle(
                color = source.copy(alpha = alpha * 0.10f),
                radius = radius,
                center = androidx.compose.ui.geometry.Offset(centerX, centerY)
            )
            drawCircle(
                color = destination.copy(alpha = alpha * 0.8f),
                radius = radius,
                center = androidx.compose.ui.geometry.Offset(centerX, centerY),
                style = Stroke(width = (3f + 12f * (1f - p)).dp.toPx())
            )
        }
    }
}

private const val MORPH_AGSL = """
uniform float2 uResolution;
uniform float2 uCenter;
uniform float uProgress;
uniform float4 uFrom;
uniform float4 uTo;

half4 main(float2 fragCoord) {
    float distanceFromCore = distance(fragCoord, uCenter);
    float radius = uProgress * length(uResolution) * 1.18;
    float edge = abs(distanceFromCore - radius);
    float ring = 1.0 - smoothstep(0.0, 22.0, edge);
    float halo = exp(-edge * 0.035);
    float fade = 1.0 - smoothstep(0.72, 1.0, uProgress);
    float wave = max(ring * 0.58, halo * 0.20) * fade;
    half3 tint = mix(half3(uFrom.rgb), half3(uTo.rgb), half(uProgress));
    return half4(tint, half(wave));
}
"""
