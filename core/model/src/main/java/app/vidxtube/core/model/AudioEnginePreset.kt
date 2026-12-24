package app.vidxtube.core.model

/**
 * Conservative, device-adaptive sound profiles. Values are preamp-safe millibels;
 * the player maps these targets onto whatever equalizer bands the device exposes.
 */
enum class AudioEnginePreset(
    val title: String,
    val gainsMillibels: List<Int>,
    val bassBoostStrength: Int = 0,
    val virtualizerStrength: Int = 0
) {
    FLAT("Flat", listOf(0, 0, 0, 0, 0)),
    BASS("Bass", listOf(550, 350, 0, -100, -150), bassBoostStrength = 220),
    VOCAL("Vocal", listOf(-150, 100, 450, 300, -100)),
    TREBLE("Treble", listOf(-100, 0, 150, 350, 450)),
    ACOUSTIC("Acoustic", listOf(350, 200, -100, 0, -100)),
    SPATIAL("Spatial", listOf(0, 100, 150, 100, 0), virtualizerStrength = 180);

    companion object {
        fun fromId(id: String?): AudioEnginePreset =
            entries.firstOrNull { it.name.equals(id, ignoreCase = true) } ?: FLAT
    }
}
