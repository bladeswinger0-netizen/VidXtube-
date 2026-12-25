package app.vidxtube.core.model

/** Device-adaptive ten-band sound profiles, mapped onto the active Android audio session. */
enum class AudioEnginePreset(val title: String, val gainsMillibels: List<Int>,
    val bassBoostStrength: Int = 0, val virtualizerStrength: Int = 0) {
    FLAT("Flat", listOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0)),
    BASS("Bass", listOf(500, 450, 350, 200, 50, 0, -50, -100, -150, -200), bassBoostStrength = 220),
    VOCAL("Vocal", listOf(-200, -150, -50, 200, 400, 450, 350, 200, 0, -100)),
    TREBLE("Treble", listOf(-150, -100, -50, 0, 100, 200, 300, 400, 450, 500)),
    ACOUSTIC("Acoustic", listOf(300, 250, 200, 100, -50, -100, 0, 100, 0, -100)),
    SPATIAL("Spatial", listOf(0, 50, 100, 100, 100, 150, 150, 100, 50, 0), virtualizerStrength = 180),
    PODCAST("Podcast", listOf(-200, -150, -100, 0, 150, 300, 350, 250, 100, -50)),
    CLASSICAL("Classical", listOf(100, 100, 50, 0, 50, 100, 150, 200, 150, 100)),
    ELECTRONIC("Electronic", listOf(350, 300, 200, 50, -50, 0, 100, 200, 300, 350)),
    NIGHT("Night", listOf(100, 100, 50, 0, 50, 100, 100, 50, 0, -50));
    companion object {
        fun fromId(id: String?): AudioEnginePreset =
            entries.firstOrNull { it.name.equals(id, ignoreCase = true) } ?: FLAT
    }
}
