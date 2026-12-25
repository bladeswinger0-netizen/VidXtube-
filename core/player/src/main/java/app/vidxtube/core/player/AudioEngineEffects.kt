package app.vidxtube.core.player

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.Virtualizer
import app.vidxtube.core.model.AudioEnginePreset
import app.vidxtube.core.model.AudioEqualizerBands

/** Owns optional DSP effects for one Media3 audio session; OEM failures never interrupt playback. */
internal class AudioEngineEffects(sessionId: Int) {
    private val equalizer: Equalizer? = runCatching { Equalizer(0, sessionId) }.getOrNull()
    private val bassBoost: BassBoost? = runCatching { BassBoost(0, sessionId) }.getOrNull()
    private val virtualizer: Virtualizer? = runCatching { Virtualizer(0, sessionId) }.getOrNull()
    fun apply(preset: AudioEnginePreset, preampMillibels: Int) {
        applyBandGains(preset.gainsMillibels, preampMillibels)
        bassBoost?.let { effect -> runCatching {
            effect.setStrength(preset.bassBoostStrength.coerceIn(0, 350).toShort())
            effect.enabled = preset.bassBoostStrength > 0
        } }
        virtualizer?.let { effect -> runCatching {
            effect.setStrength(preset.virtualizerStrength.coerceIn(0, 250).toShort())
            effect.enabled = preset.virtualizerStrength > 0
        } }
    }
    fun applyCustom(gainsMillibels: List<Int>, preampMillibels: Int) {
        require(gainsMillibels.size == 10) { "Custom EQ requires ten bands" }
        applyBandGains(gainsMillibels.map { it.coerceIn(-600, 600) }, preampMillibels)
        runCatching { bassBoost?.enabled = false }
        runCatching { virtualizer?.enabled = false }
    }
    private fun applyBandGains(gains: List<Int>, preampMillibels: Int) {
        val safeCurve = AudioEqualizerBands.applyPreampAndHeadroom(gains, preampMillibels)
        equalizer?.let { effect -> runCatching {
            val range = effect.bandLevelRange
            val minimum = range.getOrNull(0)?.toInt() ?: -1_500
            val maximum = range.getOrNull(1)?.toInt() ?: 1_500
            for (index in 0 until effect.numberOfBands.toInt()) {
                val centerHz = (effect.getCenterFreq(index.toShort()) / 1_000).coerceAtLeast(1)
                val gain = AudioEqualizerBands.gainAtFrequency(safeCurve, centerHz).coerceIn(minimum, maximum)
                effect.setBandLevel(index.toShort(), gain.toShort())
            }
            effect.enabled = true
        } }
    }
    fun release() {
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        runCatching { virtualizer?.release() }
    }
}
