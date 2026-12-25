package app.vidxtube.core.player

import android.media.audiofx.BassBoost
import android.media.audiofx.DynamicsProcessing
import android.os.Build
import android.media.audiofx.Equalizer
import android.media.audiofx.Virtualizer
import app.vidxtube.core.model.AudioEnginePreset
import app.vidxtube.core.model.AudioEqualizerBands

/** Device effects are optional; status distinguishes construction, successful application and activation. */
internal data class AudioEngineEffectStatus(
    val equalizerAvailable: Boolean,
    val equalizerActive: Boolean,
    val bassBoostAvailable: Boolean,
    val bassBoostActive: Boolean,
    val virtualizerAvailable: Boolean,
    val virtualizerActive: Boolean,
    val limiterAvailable: Boolean,
    val limiterActive: Boolean
)

/** Owns optional DSP effects for one Media3 audio session; OEM failures never interrupt playback. */
internal class AudioEngineEffects(sessionId: Int) {
    private val equalizer: Equalizer? = runCatching { Equalizer(0, sessionId) }.getOrNull()
    private val bassBoost: BassBoost? = runCatching { BassBoost(0, sessionId) }.getOrNull()
    private val virtualizer: Virtualizer? = runCatching { Virtualizer(0, sessionId) }.getOrNull()
    // Optional API 28+ post-EQ limiter; OEM effect failures never interrupt playback.
    private val limiter: DynamicsProcessing? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        runCatching {
            val stage = DynamicsProcessing.Limiter(true, true, 0, 5f, 80f, 20f, -0.5f, 0f)
            val config = DynamicsProcessing.Config.Builder(
                DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                2, false, 0, false, 0, false, 0, true
            ).setLimiterAllChannelsTo(stage).build()
            DynamicsProcessing(0, sessionId, config).apply { enabled = true }
        }.getOrNull()
    } else null

    private var equalizerApplied = false
    private var bassBoostApplied = false
    private var virtualizerApplied = false

    fun apply(preset: AudioEnginePreset, preampMillibels: Int) {
        equalizerApplied = applyBandGains(preset.gainsMillibels, preampMillibels)
        bassBoostApplied = bassBoost?.let { effect ->
            runCatching {
                effect.setStrength(preset.bassBoostStrength.coerceIn(0, 1000).toShort())
                effect.enabled = preset.bassBoostStrength > 0
                true
            }.getOrDefault(false)
        } ?: false
        virtualizerApplied = virtualizer?.let { effect ->
            runCatching {
                effect.setStrength(preset.virtualizerStrength.coerceIn(0, 1000).toShort())
                effect.enabled = preset.virtualizerStrength > 0
                true
            }.getOrDefault(false)
        } ?: false
    }

    fun applyCustom(gainsMillibels: List<Int>, preampMillibels: Int) {
        require(gainsMillibels.size == 10) { "Custom EQ requires ten bands" }
        equalizerApplied = applyBandGains(gainsMillibels.map { it.coerceIn(-600, 600) }, preampMillibels)
        bassBoostApplied = bassBoost?.let { effect ->
            runCatching { effect.enabled = false; true }.getOrDefault(false)
        } ?: false
        virtualizerApplied = virtualizer?.let { effect ->
            runCatching { effect.enabled = false; true }.getOrDefault(false)
        } ?: false
    }

    fun status(): AudioEngineEffectStatus {
        val bass = bassBoost
        val spatial = virtualizer
        return AudioEngineEffectStatus(
            equalizerAvailable = equalizer != null,
            equalizerActive = equalizer != null && equalizerApplied,
            bassBoostAvailable = bass != null,
            bassBoostActive = bass?.let { effect ->
                bassBoostApplied && runCatching { effect.enabled }.getOrDefault(false)
            } ?: false,
            virtualizerAvailable = spatial != null,
            virtualizerActive = spatial?.let { effect ->
                virtualizerApplied && runCatching { effect.enabled }.getOrDefault(false)
            } ?: false,
            limiterAvailable = limiter != null,
            limiterActive = limiter?.let { effect -> runCatching { effect.enabled }.getOrDefault(false) } ?: false
        )
    }

    private fun applyBandGains(gains: List<Int>, preampMillibels: Int): Boolean {
        val effect = equalizer ?: return false
        return runCatching {
            val safeCurve = AudioEqualizerBands.applyPreampAndHeadroom(gains, preampMillibels)
            val range = effect.bandLevelRange
            val minimum = range.getOrNull(0)?.toInt() ?: -1_500
            val maximum = range.getOrNull(1)?.toInt() ?: 1_500
            for (index in 0 until effect.numberOfBands.toInt()) {
                val centerHz = (effect.getCenterFreq(index.toShort()) / 1_000).coerceAtLeast(1)
                val gain = AudioEqualizerBands.gainAtFrequency(safeCurve, centerHz).coerceIn(minimum, maximum)
                effect.setBandLevel(index.toShort(), gain.toShort())
            }
            effect.enabled = true
            effect.enabled
        }.getOrDefault(false)
    }

    fun release() {
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        runCatching { virtualizer?.release() }
        runCatching { limiter?.release() }
        equalizerApplied = false
        bassBoostApplied = false
        virtualizerApplied = false
    }
}
