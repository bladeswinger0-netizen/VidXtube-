package app.vidxtube.core.player

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.Virtualizer
import app.vidxtube.core.model.AudioEnginePreset
import kotlin.math.floor
import kotlin.math.ln

/**
 * Owns Android's optional DSP effects for one Media3 audio session.
 * Unsupported OEM effects fail closed and never interrupt playback.
 */
internal class AudioEngineEffects(sessionId: Int) {
    private val equalizer: Equalizer? = runCatching { Equalizer(0, sessionId) }.getOrNull()
    private val bassBoost: BassBoost? = runCatching { BassBoost(0, sessionId) }.getOrNull()
    private val virtualizer: Virtualizer? = runCatching { Virtualizer(0, sessionId) }.getOrNull()

    fun apply(preset: AudioEnginePreset) {
        applyBandGains(preset.gainsMillibels)
        bassBoost?.let { effect ->
            runCatching {
                effect.setStrength(preset.bassBoostStrength.coerceIn(0, 350).toShort())
                effect.enabled = preset.bassBoostStrength > 0
            }
        }
        virtualizer?.let { effect ->
            runCatching {
                effect.setStrength(preset.virtualizerStrength.coerceIn(0, 250).toShort())
                effect.enabled = preset.virtualizerStrength > 0
            }
        }
    }

    /** Applies five user-controlled bands and disables profile-only enhancements. */
    fun applyCustom(gainsMillibels: List<Int>) {
        require(gainsMillibels.size == 5) { "Custom EQ requires five bands" }
        applyBandGains(gainsMillibels.map { it.coerceIn(-600, 600) })
        runCatching { bassBoost?.enabled = false }
        runCatching { virtualizer?.enabled = false }
    }

    private fun applyBandGains(gains: List<Int>) {
        equalizer?.let { effect ->
            runCatching {
                val range = effect.bandLevelRange
                val minimum = range.getOrNull(0)?.toInt() ?: -1_500
                val maximum = range.getOrNull(1)?.toInt() ?: 1_500
                for (index in 0 until effect.numberOfBands.toInt()) {
                    val centerHz = (effect.getCenterFreq(index.toShort()) / 1_000).coerceAtLeast(1)
                    val gain = gainAtFrequency(gains, centerHz).coerceIn(minimum, maximum)
                    effect.setBandLevel(index.toShort(), gain.toShort())
                }
                effect.enabled = true
            }
        }
    }

    fun release() {
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        runCatching { virtualizer?.release() }
    }

    private fun gainAtFrequency(gains: List<Int>, frequencyHz: Int): Int {
        if (gains.size < 2) return gains.firstOrNull() ?: 0
        val anchors = doubleArrayOf(60.0, 250.0, 1_000.0, 4_000.0, 16_000.0)
        val frequency = frequencyHz.toDouble().coerceIn(anchors.first(), anchors.last())
        val position = (ln(frequency / anchors.first()) /
            ln(anchors.last() / anchors.first()) * (gains.size - 1))
            .coerceIn(0.0, (gains.size - 1).toDouble())
        val lower = floor(position).toInt()
        val upper = (lower + 1).coerceAtMost(gains.lastIndex)
        val fraction = position - lower
        return (gains[lower] + (gains[upper] - gains[lower]) * fraction).toInt()
    }
}
