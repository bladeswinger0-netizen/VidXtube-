package app.vidxtube.core.model

import kotlin.math.floor
import kotlin.math.ln

/** Ten-band graphic-EQ reference curve. Gains are stored in millibels (100 = 1 dB). */
object AudioEqualizerBands {
    val centerFrequenciesHz = listOf(31, 62, 125, 250, 500, 1_000, 2_000, 4_000, 8_000, 16_000)
    private val legacyFrequenciesHz = listOf(60, 250, 1_000, 4_000, 16_000)
    fun normalize(gains: List<Int>?): List<Int>? {
        if (gains == null || gains.any { it !in -600..600 }) return null
        return when (gains.size) {
            10 -> gains.toList()
            5 -> centerFrequenciesHz.map { interpolate(gains, legacyFrequenciesHz, it) }
            else -> null
        }
    }
    /** Parses the persisted ten-band format without dropping or shifting malformed tokens. */
    fun parseEncoded(encoded: String?): List<Int>? {
        if (encoded == null) return null
        val tokens = encoded.split(',')
        if (tokens.size != 10) return null
        val gains = tokens.map { token -> token.trim().toIntOrNull() ?: return null }
        return normalize(gains)
    }
    fun gainAtFrequency(gains: List<Int>, frequencyHz: Int): Int {
        require(gains.size == 10) { "Ten-band EQ requires ten gains" }
        return interpolate(gains, centerFrequenciesHz, frequencyHz)
    }
    /** Applies EQ peak compensation, then user-selected preamp attenuation. */
    fun applyPreampAndHeadroom(gains: List<Int>, preampMillibels: Int): List<Int> {
        require(gains.size == 10) { "Ten-band EQ requires ten gains" }
        val headroom = gains.maxOrNull()?.coerceAtLeast(0) ?: 0
        val preamp = preampMillibels.coerceIn(-1_200, 0)
        return gains.map { (it - headroom + preamp).coerceIn(-2_400, 0) }
    }
    /** Reduces the whole curve by its largest boost, preserving its shape without digital clipping. */
    fun applyHeadroom(gains: List<Int>): List<Int> = applyPreampAndHeadroom(gains, 0)
    private fun interpolate(gains: List<Int>, frequencies: List<Int>, targetHz: Int): Int {
        require(gains.size == frequencies.size)
        val target = targetHz.coerceIn(frequencies.first(), frequencies.last()).toDouble()
        val upper = frequencies.indexOfFirst { it.toDouble() >= target }.let { if (it < 0) frequencies.lastIndex else it }
        if (upper == 0) return gains.first()
        val lower = upper - 1
        val fraction = ((ln(target) - ln(frequencies[lower].toDouble())) /
            (ln(frequencies[upper].toDouble()) - ln(frequencies[lower].toDouble()))).coerceIn(0.0, 1.0)
        return floor(gains[lower] + (gains[upper] - gains[lower]) * fraction + 0.5).toInt()
    }
}
