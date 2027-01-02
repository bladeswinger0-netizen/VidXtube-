package app.vidxtube

import android.annotation.SuppressLint
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import android.graphics.RuntimeShader
import android.os.Build
import app.vidxtube.swarlyx.service.SwarlyxRenderBudget
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.DisposableEffect
import androidx.core.content.ContextCompat
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.geometry.Offset
import androidx.compose.material3.MaterialTheme
import app.vidxtube.core.player.PcmSpectrumBus

/** Bass-reactive, palette-driven AGSL field behind the Swarlyx Chrono-Disc. */
@SuppressLint("NewApi")
@Composable
internal fun FluidNebula(modifier: Modifier = Modifier) {
    val frame by PcmSpectrumBus.frame.collectAsState()
    val context = LocalContext.current.applicationContext
    var renderBudget by remember(context) { mutableStateOf(SwarlyxRenderBudget.from(context)) }
    DisposableEffect(context) {
        val powerManager = context.getSystemService(android.content.Context.POWER_SERVICE) as? PowerManager
        val powerReceiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(context: android.content.Context?, intent: Intent?) {
                context?.let { renderBudget = SwarlyxRenderBudget.from(it) }
            }
        }
        ContextCompat.registerReceiver(
            context,
            powerReceiver,
            IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        val thermalListener = if (Build.VERSION.SDK_INT >= 29 && powerManager != null) {
            PowerManager.OnThermalStatusChangedListener {
                renderBudget = SwarlyxRenderBudget.from(context)
            }.also { powerManager.addThermalStatusListener(it) }
        } else null
        renderBudget = SwarlyxRenderBudget.from(context)
        onDispose {
            runCatching { context.unregisterReceiver(powerReceiver) }
            if (thermalListener != null && Build.VERSION.SDK_INT >= 29) {
                runCatching { powerManager?.removeThermalStatusListener(thermalListener) }
            }
        }
    }
    val scheme = MaterialTheme.colorScheme
    val primary = scheme.primary
    val secondary = scheme.secondary
    val accent = scheme.tertiary
    // PCM RMS is intentionally conservative. Combine it with the lowest FFT
    // bands and expand the response so ordinary listening produces visible motion.
    val lowBandEnergy = frame.bands.take(8).average().toFloat()
    val reactiveEnergy = maxOf(
        (frame.bassRms * 8f).coerceIn(0f, 1f),
        (lowBandEnergy * 3.5f).coerceIn(0f, 1f)
    )
    val shader = remember {
        if (Build.VERSION.SDK_INT >= 33) runCatching { RuntimeShader(FLUID_NEBULA_AGSL) }.getOrNull()
        else null
    }
    val brush = remember(shader) { shader?.let(::ShaderBrush) }

    Canvas(modifier.fillMaxSize()) {
        if (shader != null && brush != null) {
            shader.setFloatUniform("uResolution", size.width, size.height)
            val budgetedEnergy = reactiveEnergy * renderBudget.energyScale
            shader.setFloatUniform("uTime", frame.sequence.toFloat() * 0.035f * renderBudget.motionScale)
            shader.setFloatUniform("uBassEnergy", budgetedEnergy)
            shader.setFloatUniform("uColorPrimary", primary.red, primary.green, primary.blue, primary.alpha)
            shader.setFloatUniform("uColorSecondary", secondary.red, secondary.green, secondary.blue, secondary.alpha)
            shader.setFloatUniform("uColorAccent", accent.red, accent.green, accent.blue, accent.alpha)
            drawRect(brush)
        } else {
            val budgetedEnergy = reactiveEnergy * renderBudget.energyScale
            val radius = size.minDimension * (0.30f + budgetedEnergy * 0.22f)
            drawCircle(primary.copy(alpha = 0.055f + budgetedEnergy * 0.24f), radius,
                Offset(size.width * 0.28f, size.height * 0.48f))
            drawCircle(secondary.copy(alpha = 0.055f + budgetedEnergy * 0.27f), radius * 0.82f,
                Offset(size.width * 0.72f, size.height * 0.56f))
            drawCircle(accent.copy(alpha = 0.025f + budgetedEnergy * 0.16f), radius * 0.56f,
                Offset(size.width * 0.52f, size.height * 0.34f))
        }
    }
}

private const val FLUID_NEBULA_AGSL = """
uniform float2 uResolution;
uniform float uTime;
uniform float uBassEnergy;
uniform float4 uColorPrimary;
uniform float4 uColorSecondary;
uniform float4 uColorAccent;

float hash21(float2 p) {
    p = fract(p * float2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}
float noise2(float2 p) {
    float2 i = floor(p);
    float2 f = fract(p);
    float2 u = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash21(i), hash21(i + float2(1.0, 0.0)), u.x),
               mix(hash21(i + float2(0.0, 1.0)), hash21(i + float2(1.0, 1.0)), u.x), u.y);
}
half4 main(float2 fragCoord) {
    float2 uv = fragCoord / max(uResolution, float2(1.0));
    float pulse = 1.0 + uBassEnergy * 0.90;
    float drift = uTime * (0.18 + uBassEnergy * 0.30);
    float n1 = noise2(uv * 3.2 * pulse + float2(drift, -drift * 0.68));
    float n2 = noise2(uv * 5.5 - float2(drift * 0.78, drift * 1.22) + n1);
    half4 base = mix(half4(uColorPrimary), half4(uColorSecondary), half(n1));
    half4 chroma = mix(base, half4(uColorAccent), half(n2 * (0.42 + uBassEnergy * 0.34)));
    float vignette = 1.0 - smoothstep(0.25, 1.15, length(uv - 0.5));
    float bassGlow = 0.48 + uBassEnergy * 0.78;
    return half4(chroma.rgb, chroma.a * half(vignette * bassGlow * 0.72));
}
"""
