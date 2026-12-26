package app.vidxtube.core.player

import kotlin.math.abs

/** Linked-channel, sample-peak limiter math. No look-ahead or true-peak claim is made. */
internal object PeakLimiterMath {
    fun processFrame(
        samples: FloatArray,
        previousGain: Float,
        ceiling: Float = 0.8912509f, // -1 dBFS
        releaseCoefficient: Float
    ): Float {
        require(samples.isNotEmpty())
        val safeCeiling = ceiling.coerceIn(0.01f, 1f)
        val safePrevious = previousGain.takeIf(Float::isFinite)?.coerceIn(0f, 1f) ?: 1f
        var peak = 0f
        for (index in samples.indices) {
            // Malformed float PCM must never poison the gain envelope or output buffer.
            val sample = samples[index].takeIf(Float::isFinite) ?: 0f
            samples[index] = sample
            peak = maxOf(peak, abs(sample))
        }
        val targetGain = if (peak > safeCeiling) safeCeiling / peak else 1f
        val safeRelease = releaseCoefficient.takeIf(Float::isFinite)?.coerceIn(0f, 1f) ?: 0f
        val gain = if (targetGain < safePrevious) {
            targetGain // immediate attack prevents sample overshoot
        } else {
            safePrevious + (1f - safePrevious) * safeRelease
        }.coerceIn(0f, 1f)
        for (index in samples.indices) {
            samples[index] = (samples[index] * gain).coerceIn(-safeCeiling, safeCeiling)
        }
        return gain
    }
}
