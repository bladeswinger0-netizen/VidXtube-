package app.vidxtube.core.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PeakLimiterMathTest {
    @Test fun linkedChannelsStayBelowSamplePeakCeiling() {
        val frame = floatArrayOf(1.4f, 0.7f)
        val gain = PeakLimiterMath.processFrame(frame, 1f, releaseCoefficient = 0.01f)
        assertTrue(gain < 1f)
        assertTrue(frame.all { kotlin.math.abs(it) <= 0.8912509f })
        assertEquals(frame[0] / frame[1], 2f, 0.0001f)
    }

    @Test fun limiterReleasesGraduallyAfterPeakFalls() {
        val loud = floatArrayOf(1.2f, 1.2f)
        val reduced = PeakLimiterMath.processFrame(loud, 1f, releaseCoefficient = 0.01f)
        val quiet = floatArrayOf(0.2f, 0.2f)
        val recovered = PeakLimiterMath.processFrame(quiet, reduced, releaseCoefficient = 0.01f)
        assertTrue(recovered > reduced)
        assertTrue(recovered < 1f)
    }

    @Test fun quietAudioPassesAtUnityGain() {
        val frame = floatArrayOf(0.2f, -0.4f)
        val gain = PeakLimiterMath.processFrame(frame, 1f, releaseCoefficient = 0.01f)
        assertEquals(1f, gain, 0f)
        assertEquals(0.2f, frame[0], 0f)
        assertEquals(-0.4f, frame[1], 0f)
    }
}
