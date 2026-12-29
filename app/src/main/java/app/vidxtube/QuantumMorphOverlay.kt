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
    refractionShader: RuntimeShader? = null,
    onFinished: () -> Unit
) {
    if (trigger == 0) return
    val progress = remember { Animatable(0f) }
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
        if (refractionShader != null && Build.VERSION.SDK_INT >= 33) {
            refractionShader.setFloatUniform("uResolution", size.width, size.height)
            refractionShader.setFloatUniform("uCenter", centerX, centerY)
            refractionShader.setFloatUniform("uProgress", p)
            refractionShader.setFloatUniform("uFrom", source.red, source.green, source.blue, 1f)
            refractionShader.setFloatUniform("uTo", destination.red, destination.green, destination.blue, 1f)
        }
        // Always render a visible shockwave on top of the refraction pass. Previously
        // the API 33+ path only updated shader uniforms, so a timing/layer-order issue
        // could make the whole morph appear invisible even though the transition ran.
        val radius = maxRadius * p
        val fade = (1f - p).coerceIn(0f, 1f)
        drawCircle(
            color = source.copy(alpha = fade * 0.12f),
            radius = radius,
            center = androidx.compose.ui.geometry.Offset(centerX, centerY)
        )
        drawCircle(
            color = destination.copy(alpha = fade * 0.92f),
            radius = radius,
            center = androidx.compose.ui.geometry.Offset(centerX, centerY),
            style = Stroke(width = (4f + 14f * (1f - p)).dp.toPx())
        )
        drawCircle(
            color = Color.White.copy(alpha = fade * 0.55f),
            radius = radius * 0.985f,
            center = androidx.compose.ui.geometry.Offset(centerX, centerY),
            style = Stroke(width = 1.5.dp.toPx())
        )
    }
}

internal fun createQuantumMorphRefractionShader(): RuntimeShader? =
    if (Build.VERSION.SDK_INT >= 33) runCatching { RuntimeShader(MORPH_REFRACTION_AGSL) }.getOrNull()
    else null

private const val MORPH_REFRACTION_AGSL = """
uniform shader content;
uniform float2 uResolution;
uniform float2 uCenter;
uniform float uProgress;
uniform float4 uFrom;
uniform float4 uTo;

half4 main(float2 fragCoord) {
    float2 safeResolution = max(uResolution, float2(1.0));
    float2 delta = fragCoord - uCenter;
    float distanceFromCore = length(delta);
    float radius = uProgress * length(safeResolution) * 1.18;
    float edge = distanceFromCore - radius;
    float ring = exp(-(edge * edge) / (2.0 * 17.0 * 17.0));
    float2 radial = delta / max(distanceFromCore, 0.001);
    float displacement = 22.0 * ring * (1.0 - smoothstep(0.86, 1.0, uProgress));
    float2 warpedCoord = clamp(fragCoord + radial * displacement, float2(0.0), safeResolution);
    half4 scene = content.eval(warpedCoord);
    float tintAmount = ring * 0.20 * (1.0 - smoothstep(0.72, 1.0, uProgress));
    half3 tint = mix(half3(uFrom.rgb), half3(uTo.rgb), half(uProgress));
    return half4(mix(scene.rgb, tint, half(tintAmount)), scene.a);
}
"""
