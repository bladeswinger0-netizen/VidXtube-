package app.vidxtube.core.player

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin

class PcmSpectrumTapTest {
    @Test
    fun pcm16IsPassedThroughAndPublishesSpectrumAndBassEnergy() {
        val tap = PcmSpectrumTap(fftSize = 1024, outputBands = 48)
        val format = AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_16BIT)
        assertEquals(format, tap.configure(format))

        val pcm = ByteBuffer.allocate(1024 * 2 * 2).order(ByteOrder.LITTLE_ENDIAN)
        repeat(1024) { index ->
            val sample = (sin(2.0 * PI * 72.0 * index / 48_000.0) * 18_000.0).toInt().toShort()
            pcm.putShort(sample)
            pcm.putShort(sample)
        }
        pcm.flip()
        val originalBytes = pcm.remaining()
        tap.queueInput(pcm)
        assertEquals(originalBytes, tap.getOutput().remaining())

        val frame = PcmSpectrumBus.frame.value
        assertEquals(48, frame.bands.size)
        assertTrue(frame.bassRms > 0f)
        assertTrue(frame.bands.any { it > 0f })
        assertEquals(48_000, frame.sampleRateHz)
    }

    @Test
    fun floatPcmIsSupportedAndPassedThrough() {
        val tap = PcmSpectrumTap(fftSize = 1024, outputBands = 48)
        val format = AudioProcessor.AudioFormat(48_000, 1, C.ENCODING_PCM_FLOAT)
        assertEquals(format, tap.configure(format))
        val pcm = ByteBuffer.allocate(1024 * 4).order(ByteOrder.LITTLE_ENDIAN)
        repeat(1024) { index ->
            pcm.putFloat(sin(2.0 * PI * 90.0 * index / 48_000.0).toFloat() * 0.7f)
        }
        pcm.flip()
        val originalBytes = pcm.remaining()
        tap.queueInput(pcm)
        assertEquals(originalBytes, tap.getOutput().remaining())
        assertTrue(PcmSpectrumBus.frame.value.bands.any { it > 0f })
    }

    @Test
    fun unsupportedPcmEncodingDoesNotActivateTap() {
        val tap = PcmSpectrumTap()
        val format = AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_8BIT)
        assertEquals(AudioProcessor.AudioFormat.NOT_SET, tap.configure(format))
        assertTrue(!tap.isActive())
    }
}
