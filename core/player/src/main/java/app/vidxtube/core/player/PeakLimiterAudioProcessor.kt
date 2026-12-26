package app.vidxtube.core.player

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.exp

/**
 * Low-latency linked-channel PCM sample-peak limiter. It passes unsupported PCM
 * encodings through untouched and never changes frame count or channel layout.
 */
@androidx.media3.common.util.UnstableApi
internal class PeakLimiterAudioProcessor : BaseAudioProcessor() {
    @Volatile var enabled: Boolean = false
    private var gain = 1f
    private var releaseCoefficient = 0.01f
    private var frameSamples = FloatArray(2)
    private var encoding = C.ENCODING_INVALID
    private var channels = 0

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        encoding = inputAudioFormat.encoding
        channels = inputAudioFormat.channelCount
        if (encoding != C.ENCODING_PCM_16BIT && encoding != C.ENCODING_PCM_FLOAT) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        if (channels <= 0) return AudioProcessor.AudioFormat.NOT_SET
        frameSamples = FloatArray(channels)
        releaseCoefficient = (1.0 - exp(-1.0 / (0.08 * inputAudioFormat.sampleRate.coerceAtLeast(1))))
            .toFloat().coerceIn(0f, 1f)
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val bytesPerSample = if (encoding == C.ENCODING_PCM_FLOAT) 4 else 2
        val frameBytes = channels * bytesPerSample
        val input = inputBuffer.order(ByteOrder.nativeOrder())
        val usableBytes = input.remaining() - input.remaining() % frameBytes
        val output = replaceOutputBuffer(usableBytes).order(ByteOrder.nativeOrder())
        if (!enabled) {
            val oldLimit = input.limit()
            input.limit(input.position() + usableBytes)
            output.put(input)
            input.limit(oldLimit)
            output.flip()
            return
        }
        val frames = usableBytes / frameBytes
        repeat(frames) {
            for (channel in 0 until channels) {
                frameSamples[channel] = if (encoding == C.ENCODING_PCM_FLOAT) {
                    input.float
                } else {
                    input.short / 32768f
                }
            }
            gain = PeakLimiterMath.processFrame(frameSamples, gain, releaseCoefficient = releaseCoefficient)
            for (sample in frameSamples) {
                if (encoding == C.ENCODING_PCM_FLOAT) {
                    output.putFloat(sample)
                } else {
                    output.putShort((sample * 32767f).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort())
                }
            }
        }
        output.flip()
    }

    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
        gain = 1f
    }

    override fun onReset() {
        gain = 1f
        channels = 0
        encoding = C.ENCODING_INVALID
        frameSamples = FloatArray(2)
    }
}
