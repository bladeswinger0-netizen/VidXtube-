package app.vidxtube.core.player

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.Virtualizer
import app.vidxtube.core.model.AudioEnginePreset
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.ln

/**
 * Owns Android's real audio-session effects for the shared Media3 player.
 * Every effect is optional: unsupported OEM implementations fail closed without
 * interrupting playback. No effect is created for a UI-only or guessed session.
 */
internal class AudioEngineEffects(sessionId: Int) {
    private val equalizer: Equalizer? = runCatching { Equalizer(0, sessionId) }.getOrNull()
    private val bassBoost: BassBoost? = runCatching { BassBoost(0, sessionId) }.getOrNull()
    private val virtualizer: Virtualizer? = runCatching { Virtualizer(0, sessionId) }.getOrNull()

    fun apply(preset: AudioEnginePreset) {
        equalizer?.let { effect ->
            runCatching {
                val range = effect.bandLevelRange
                val minimum = range[0].toInt()
                val maximum = range[1].toInt()
                for (index in 0 until effect.numberOfBands.toInt()) {
                    val band = index.toShort()
                    val centerHz = (effect.getCenterFreq(band) / 1_000).coerceAtLeast(1)
                    val gain = gainAtFrequency(preset.gainsMillibels, centerHz)
                        .coerceIn(minimum, maximum)
                    effect.setBandLevel(band, gain.toShort())
                }
                effect.enabled = true
            }
        }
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

    fun release() {
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        runCatching { virtualizer?.release() }
    }

    private fun gainAtFrequency(gains: List<Int>, frequencyHz: Int): Int {
        if (gains.size < 2) return gains.firstOrNull() ?: 0
        val targets = doubleArrayOf(60.0, 250.0, 1_000.0, 4_000.0, 16_000.0)
        val frequency = frequencyHz.toDouble().coerceIn(targets.first(), targets.last())
        val position = (ln(frequency / targets.first()) /
            ln(targets.last() / targets.first()) * (gains.size - 1))
            .coerceIn(0.0, (gains.size - 1).toDouble())
        val lower = floor(position).toInt()
        val upper = (lower + 1).coerceAtMost(gains.lastIndex)
        val fraction = position - lower
        return (gains[lower] + (gains[upper] - gains[lower]) * fraction).toInt()
    }
}
