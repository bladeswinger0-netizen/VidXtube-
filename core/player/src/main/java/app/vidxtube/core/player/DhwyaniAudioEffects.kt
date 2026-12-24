package app.vidxtube.core.player

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.Virtualizer
import kotlin.math.roundToInt

/**
 * Device-backed DSP for Dhwyani. Android vendors may omit individual effects;
 * unsupported effects are skipped without interrupting playback.
 */
internal class DhwyaniAudioEffects {
    private var sessionId: Int = 0
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var virtualizer: Virtualizer? = null
    private var activePreset: String = "FLAT"

    fun attach(audioSessionId: Int, preset: String) {
        if (audioSessionId <= 0) return
        if (sessionId != audioSessionId) {
            releaseEffects()
            sessionId = audioSessionId
            equalizer = runCatching { Equalizer(0, audioSessionId).apply { enabled = true } }.getOrNull()
            bassBoost = runCatching { BassBoost(0, audioSessionId).apply { enabled = true } }.getOrNull()
            virtualizer = runCatching { Virtualizer(0, audioSessionId).apply { enabled = true } }.getOrNull()
        }
        applyPreset(preset)
    }

    fun applyPreset(preset: String) {
        val normalized = preset.uppercase().takeIf { it in PRESETS } ?: "FLAT"
        activePreset = normalized
        val eq = equalizer ?: return
        runCatching {
            val range = eq.bandLevelRange
            val min = range.getOrNull(0)?.toInt() ?: -1500
            val max = range.getOrNull(1)?.toInt() ?: 1500
            val count = eq.numberOfBands.toInt()
            for (index in 0 until count) {
                val centerHz = eq.getCenterFreq(index.toShort()).toInt() / 1000
                val gain = profileGain(normalized, centerHz)
                val level = (gain * 100.0).roundToInt().coerceIn(min, max).toShort()
                eq.setBandLevel(index.toShort(), level)
            }
            eq.enabled = true
        }
        runCatching {
            bassBoost?.setStrength((if (normalized == "BASS") 650 else 0).toShort())
            bassBoost?.enabled = normalized == "BASS"
        }
        runCatching {
            virtualizer?.setStrength((if (normalized == "SPATIAL") 450 else 0).toShort())
            virtualizer?.enabled = normalized == "SPATIAL"
        }
    }

    private fun profileGain(preset: String, frequencyHz: Int): Double {
        val anchors = when (preset) {
            "BASS" -> listOf(60 to 5.0, 230 to 4.0, 910 to 1.0, 3600 to 0.0, 14000 to -1.0)
            "VOCAL" -> listOf(60 to -2.0, 230 to 0.0, 910 to 4.0, 3600 to 3.0, 14000 to 0.0)
            "TREBLE" -> listOf(60 to -1.0, 230 to 0.0, 910 to 1.0, 3600 to 4.0, 14000 to 5.0)
            "ACOUSTIC" -> listOf(60 to 3.0, 230 to 1.0, 910 to 0.0, 3600 to 2.0, 14000 to 3.0)
            else -> listOf(60 to 0.0, 230 to 0.0, 910 to 0.0, 3600 to 0.0, 14000 to 0.0)
        }
        if (frequencyHz <= anchors.first().first) return anchors.first().second
        if (frequencyHz >= anchors.last().first) return anchors.last().second
        val upper = anchors.indexOfFirst { it.first >= frequencyHz }.coerceAtLeast(1)
        val (lowHz, lowGain) = anchors[upper - 1]
        val (highHz, highGain) = anchors[upper]
        val fraction = (frequencyHz - lowHz).toDouble() / (highHz - lowHz)
        return lowGain + (highGain - lowGain) * fraction
    }

    fun release() {
        releaseEffects()
        sessionId = 0
    }

    private fun releaseEffects() {
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        runCatching { virtualizer?.release() }
        equalizer = null
        bassBoost = null
        virtualizer = null
    }

    companion object {
        val PRESETS = setOf("FLAT", "BASS", "VOCAL", "TREBLE", "ACOUSTIC", "SPATIAL")
    }
}
