package app.vidxtube.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioEnginePresetTest {
    @Test fun everyProfileHasFiveReferenceBands() {
        AudioEnginePreset.entries.forEach { assertEquals(5, it.gainsMillibels.size) }
    }

    @Test fun profilesStayWithinConservativeGainBounds() {
        AudioEnginePreset.entries.forEach { preset ->
            assertTrue(preset.gainsMillibels.all { it in -300..600 })
            assertTrue(preset.bassBoostStrength in 0..350)
            assertTrue(preset.virtualizerStrength in 0..250)
        }
    }

    @Test fun unknownProfileFallsBackToFlat() {
        assertEquals(AudioEnginePreset.FLAT, AudioEnginePreset.fromId("unknown"))
    }

    @Test fun presetIdsAreCaseInsensitive() {
        assertEquals(AudioEnginePreset.VOCAL, AudioEnginePreset.fromId("vocal"))
    }
}
