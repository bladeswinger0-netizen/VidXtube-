package app.vidxtube.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioEnginePresetTest {
    @Test fun everyProfileHasTenReferenceBands() {
        AudioEnginePreset.entries.forEach { assertEquals(10, it.gainsMillibels.size) }
    }
    @Test fun profilesStayWithinConservativeGainBounds() {
        AudioEnginePreset.entries.forEach { preset ->
            assertTrue(preset.gainsMillibels.all { it in -300..600 })
            assertTrue(preset.bassBoostStrength in 0..350)
            assertTrue(preset.virtualizerStrength in 0..250)
        }
    }
    @Test fun expandedProfilesHaveDistinctIntentAndStableIds() {
        assertEquals(AudioEnginePreset.PODCAST, AudioEnginePreset.fromId("podcast"))
        assertEquals(AudioEnginePreset.CLASSICAL, AudioEnginePreset.fromId("CLASSICAL"))
        assertEquals(AudioEnginePreset.ELECTRONIC, AudioEnginePreset.fromId("electronic"))
        assertEquals(AudioEnginePreset.NIGHT, AudioEnginePreset.fromId("night"))
        assertTrue(AudioEnginePreset.PODCAST.gainsMillibels[5] > AudioEnginePreset.PODCAST.gainsMillibels[0])
        assertTrue(AudioEnginePreset.ELECTRONIC.gainsMillibels.first() > AudioEnginePreset.ELECTRONIC.gainsMillibels[4])
        assertTrue(AudioEnginePreset.entries.map { it.gainsMillibels }.distinct().size == AudioEnginePreset.entries.size)
    }
    @Test fun unknownProfileFallsBackToFlat() {
        assertEquals(AudioEnginePreset.FLAT, AudioEnginePreset.fromId("unknown"))
    }
    @Test fun presetIdsAreCaseInsensitive() {
        assertEquals(AudioEnginePreset.VOCAL, AudioEnginePreset.fromId("vocal"))
    }
    @Test fun legacyFiveBandSettingsExpandToTenBands() {
        val normalized = AudioEqualizerBands.normalize(listOf(0, 100, 200, 300, 400))
        assertEquals(10, normalized?.size)
        assertEquals(0, normalized?.first())
        assertEquals(400, normalized?.last())
        assertEquals(100, normalized?.get(3))
    }
    @Test fun invalidCustomCurvesAreRejected() {
        assertNull(AudioEqualizerBands.normalize(listOf(0, 1, 2)))
        assertNull(AudioEqualizerBands.normalize(List(10) { 700 }))
    }
    @Test fun persistedCustomEqRequiresExactlyTenValidTokens() {
        val valid = (0 until 10).joinToString(",") { (it * 10).toString() }
        assertEquals((0 until 10).map { it * 10 }, AudioEqualizerBands.parseEncoded(valid))
        assertNull(AudioEqualizerBands.parseEncoded(null))
        assertNull(AudioEqualizerBands.parseEncoded("1,2,3,4,5,6,7,8,9"))
        assertNull(AudioEqualizerBands.parseEncoded("1,2,3,4,5,6,7,8,9,10,11"))
        assertNull(AudioEqualizerBands.parseEncoded("1,2,3,4,5,6,7,8,broken,10"))
        assertNull(AudioEqualizerBands.parseEncoded("1,2,3,4,5,6,7,8,9,700"))
        assertNull(AudioEqualizerBands.parseEncoded("1,,3,4,5,6,7,8,9,10"))
    }
    @Test fun frequencyInterpolationUsesLogarithmicAnchors() {
        val gains = listOf(0, 100, 200, 300, 400, 500, 400, 300, 200, 100)
        assertEquals(500, AudioEqualizerBands.gainAtFrequency(gains, 1_000))
        assertEquals(0, AudioEqualizerBands.gainAtFrequency(gains, 1))
    }
    @Test fun headroomCompensationNeverLeavesPositiveBandGain() {
        val safe = AudioEqualizerBands.applyHeadroom(listOf(100, 200, 300, 400, 500, 600, 500, 400, 300, 200))
        assertEquals(0, safe.maxOrNull())
        assertEquals(0, safe[5])
        assertEquals(-500, safe.first())
    }
    @Test fun flatCurveNeedsNoHeadroomReduction() {
        assertEquals(List(10) { 0 }, AudioEqualizerBands.applyHeadroom(List(10) { 0 }))
    }
    @Test fun preampOnlyAttenuatesAndPreservesAutomaticPeakHeadroom() {
        val curve = listOf(100, 200, 300, 400, 500, 600, 500, 400, 300, 200)
        val safe = AudioEqualizerBands.applyPreampAndHeadroom(curve, -300)
        assertEquals(-300, safe.maxOrNull())
        assertEquals(-800, safe.first())
        assertTrue(safe.all { it <= 0 })
    }
    @Test fun preampIsClampedToSafeAttenuationRange() {
        val flat = List(10) { 0 }
        assertEquals(List(10) { -1_200 }, AudioEqualizerBands.applyPreampAndHeadroom(flat, -9_999))
        assertEquals(flat, AudioEqualizerBands.applyPreampAndHeadroom(flat, 500))
    }
}
