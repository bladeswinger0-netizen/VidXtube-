package app.vidxtube.swarlyx.service

import android.content.Context
import android.os.Build
import android.os.PowerManager
import kotlin.math.max
import kotlin.math.min

/** Rendering limits are advisory: they reduce visual workload without changing audio playback. */
internal data class SwarlyxRenderBudget(val motionScale: Float, val energyScale: Float) {
    companion object {
        fun from(context: Context): SwarlyxRenderBudget {
            val power = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            val saver = power?.isPowerSaveMode == true
            val thermal = if (Build.VERSION.SDK_INT >= 29) power?.currentThermalStatus
                ?: PowerManager.THERMAL_STATUS_NONE else PowerManager.THERMAL_STATUS_NONE
            val thermalScale = when {
                thermal >= PowerManager.THERMAL_STATUS_SEVERE -> 0.18f
                thermal >= PowerManager.THERMAL_STATUS_MODERATE -> 0.42f
                thermal >= PowerManager.THERMAL_STATUS_LIGHT -> 0.68f
                else -> 1f
            }
            val scale = min(thermalScale, if (saver) 0.55f else 1f)
            return SwarlyxRenderBudget(max(0.12f, scale), max(0.20f, scale))
        }
    }
}

internal data class SwarlyxMoodFeatures(val bpm: Float, val energy: Float, val warmth: Float, val valence: Float)
internal enum class SwarlyxMood(val label: String) { CALM("Calm"), DREAM("Dream"), FLOW("Flow"), SPARK("Spark"), INTENSE("Intense") }

internal object SwarlyxMoodClassifier {
    fun classify(features: SwarlyxMoodFeatures): SwarlyxMood {
        val bpm = features.bpm.coerceIn(40f, 220f)
        val energy = features.energy.coerceIn(0f, 1f)
        val warmth = features.warmth.coerceIn(0f, 1f)
        val valence = features.valence.coerceIn(0f, 1f)
        return when {
            energy > 0.78f || bpm >= 150f -> SwarlyxMood.INTENSE
            energy > 0.58f && valence >= 0.48f -> SwarlyxMood.SPARK
            energy < 0.30f && bpm < 92f -> if (warmth < 0.42f) SwarlyxMood.DREAM else SwarlyxMood.CALM
            else -> SwarlyxMood.FLOW
        }
    }
}

internal data class SwarlyxOrb(val x: Float, val y: Float, val radius: Float)
internal object SwarlyxOrbLayout {
    fun place(count: Int, width: Float, height: Float, seed: Int = 17): List<SwarlyxOrb> {
        if (count <= 0 || width <= 0f || height <= 0f) return emptyList()
        val random = java.util.Random(seed.toLong())
        val result = mutableListOf<SwarlyxOrb>()
        val radius = min(width, height) * 0.075f
        repeat(count.coerceAtMost(80)) { index ->
            var candidate: SwarlyxOrb? = null
            repeat(48) {
                val r = radius * (0.78f + random.nextFloat() * 0.42f)
                val orb = SwarlyxOrb(r + random.nextFloat() * (width - 2f * r).coerceAtLeast(0f),
                    r + random.nextFloat() * (height - 2f * r).coerceAtLeast(0f), r)
                if (result.none { other ->
                    val dx = other.x - orb.x; val dy = other.y - orb.y
                    dx * dx + dy * dy < (other.radius + orb.radius) * (other.radius + orb.radius)
                }) candidate = orb
            }
            if (candidate == null) {
                val columns = max(1, (width / (radius * 2.2f)).toInt())
                candidate = SwarlyxOrb(
                    (radius + (index % columns) * radius * 2.2f).coerceAtMost(width - radius),
                    (radius + (index / columns) * radius * 2.2f).coerceAtMost(height - radius), radius
                )
            }
            result += candidate
        }
        return result
    }
}

internal object SwarlyxStreamRecoveryPolicy {
    const val MAX_REFRESHES = 2
    const val FIRST_BACKOFF_MS = 350L
    const val SECOND_BACKOFF_MS = 900L
    fun shouldRefresh(statusCode: Int, refreshes: Int) =
        statusCode in setOf(403, 410) && refreshes < MAX_REFRESHES
    fun backoffMs(refreshIndex: Int) = if (refreshIndex <= 0) FIRST_BACKOFF_MS else SECOND_BACKOFF_MS
}
