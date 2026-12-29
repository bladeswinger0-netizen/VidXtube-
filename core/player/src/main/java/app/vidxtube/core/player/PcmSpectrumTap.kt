@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package app.vidxtube.core.player

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.sqrt

data class PcmSpectrumFrame(
    val bands: List<Float>,
    val bassRms: Float,
    val sampleRateHz: Int,
    val sequence: Long
)

/** In-process, read-only signal bus; no microphone or recording permission is used. */
object PcmSpectrumBus {
    private val mutableFrame = MutableStateFlow(PcmSpectrumFrame(List(48) { 0f }, 0f, 0, 0L))
    val frame: StateFlow<PcmSpectrumFrame> = mutableFrame.asStateFlow()
    internal fun publish(frame: PcmSpectrumFrame) { mutableFrame.value = frame }
}

/** Pass-through Media3 PCM tap with a Hann-windowed radix-2 FFT and bass RMS. */
class PcmSpectrumTap(
    private val fftSize: Int = 1024,
    private val outputBands: Int = 48
) : AudioProcessor {
    private var inputFormat = AudioProcessor.AudioFormat.NOT_SET
    private var outputBuffer: ByteBuffer = AudioProcessor.EMPTY_BUFFER
    private var ended = false
    private val real = FloatArray(fftSize)
    private val imaginary = FloatArray(fftSize)
    private val window = FloatArray(fftSize) { i ->
        (0.5 - 0.5 * cos(2.0 * PI * i / (fftSize - 1))).toFloat()
    }
    private var filled = 0
    private var sequence = 0L

    init {
        require(fftSize >= 256 && fftSize.countOneBits() == 1)
        require(outputBands in 8..128)
    }

    override fun configure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        val supported = inputAudioFormat.encoding == C.ENCODING_PCM_16BIT ||
            inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT
        inputFormat = if (supported) inputAudioFormat else AudioProcessor.AudioFormat.NOT_SET
        return inputFormat
    }

    override fun isActive(): Boolean = inputFormat != AudioProcessor.AudioFormat.NOT_SET

    override fun queueInput(inputBuffer: ByteBuffer) {
        outputBuffer = inputBuffer
        if (!isActive()) return
        val channels = inputFormat.channelCount.coerceAtLeast(1)
        val bytesPerSample = if (inputFormat.encoding == C.ENCODING_PCM_FLOAT) 4 else 2
        val bytesPerFrame = channels * bytesPerSample
        val limit = inputBuffer.limit()
        var offset = inputBuffer.position()
        val view = inputBuffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        while (offset + bytesPerFrame <= limit) {
            var mono = 0f
            repeat(channels) { channel ->
                val sampleOffset = offset + channel * bytesPerSample
                mono += if (inputFormat.encoding == C.ENCODING_PCM_FLOAT) {
                    view.getFloat(sampleOffset).coerceIn(-1f, 1f)
                } else view.getShort(sampleOffset) / 32768f
            }
            real[filled++] = mono / channels
            offset += bytesPerFrame
            if (filled == fftSize) {
                publishSpectrum(inputFormat.sampleRate)
                filled = 0
            }
        }
    }

    private fun publishSpectrum(sampleRate: Int) {
        for (i in 0 until fftSize) {
            real[i] *= window[i]
            imaginary[i] = 0f
        }
        var j = 0
        for (i in 1 until fftSize) {
            var bit = fftSize shr 1
            while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
            j = j xor bit
            if (i < j) {
                val r = real[i]; real[i] = real[j]; real[j] = r
                val im = imaginary[i]; imaginary[i] = imaginary[j]; imaginary[j] = im
            }
        }
        var length = 2
        while (length <= fftSize) {
            val angle = -2.0 * PI / length
            val stepR = cos(angle).toFloat()
            val stepI = sin(angle).toFloat()
            var start = 0
            while (start < fftSize) {
                var wr = 1f; var wi = 0f
                for (k in 0 until length / 2) {
                    val even = start + k
                    val odd = even + length / 2
                    val tr = wr * real[odd] - wi * imaginary[odd]
                    val ti = wr * imaginary[odd] + wi * real[odd]
                    real[odd] = real[even] - tr
                    imaginary[odd] = imaginary[even] - ti
                    real[even] += tr
                    imaginary[even] += ti
                    val nextWr = wr * stepR - wi * stepI
                    wi = wr * stepI + wi * stepR
                    wr = nextWr
                }
                start += length
            }
            length = length shl 1
        }
        val magnitudes = FloatArray(fftSize / 2) { index ->
            sqrt(real[index] * real[index] + imaginary[index] * imaginary[index]) / (fftSize / 2f)
        }
        val bands = List(outputBands) { band ->
            val low = (1 + band * (magnitudes.size - 1) / outputBands).coerceAtLeast(1)
            val high = (1 + (band + 1) * (magnitudes.size - 1) / outputBands)
                .coerceAtLeast(low + 1).coerceAtMost(magnitudes.size)
            val mean = (low until high).sumOf { magnitudes[it].toDouble() } / (high - low)
            (ln(1.0 + mean * 90.0) / ln(91.0)).toFloat().coerceIn(0f, 1f)
        }
        val bassEnd = (fftSize * 180 / sampleRate.coerceAtLeast(1)).coerceIn(2, magnitudes.lastIndex)
        val bass = sqrt((1 until bassEnd).sumOf { index ->
            val value = magnitudes[index].toDouble()
            value * value
        } / (bassEnd - 1)).toFloat().coerceIn(0f, 1f)
        PcmSpectrumBus.publish(PcmSpectrumFrame(bands, bass, sampleRate, ++sequence))
    }

    override fun getOutput(): ByteBuffer = outputBuffer.also { outputBuffer = AudioProcessor.EMPTY_BUFFER }
    override fun queueEndOfStream() { ended = true }
    override fun isEnded(): Boolean = ended && outputBuffer === AudioProcessor.EMPTY_BUFFER
    override fun flush() { outputBuffer = AudioProcessor.EMPTY_BUFFER; ended = false; filled = 0 }
    override fun reset() {
        flush()
        inputFormat = AudioProcessor.AudioFormat.NOT_SET
        sequence = 0L
    }
}
