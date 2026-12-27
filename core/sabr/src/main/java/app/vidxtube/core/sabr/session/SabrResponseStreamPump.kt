package app.vidxtube.core.sabr.session

import app.vidxtube.core.sabr.media.CompletedSabrSegment
import app.vidxtube.core.sabr.media.SabrUmpResponseProcessor
import app.vidxtube.core.sabr.protocol.DecodedUmpPart
import java.io.InputStream

data class SabrStreamPumpResult(
    val completedSegments: List<CompletedSabrSegment>,
    val controlParts: List<DecodedUmpPart>,
    val bytesRead: Long
)

/** Incremental bounded response reader; never buffers the complete HTTP response. */
object SabrResponseStreamPump {
    const val DEFAULT_MAX_RESPONSE_BYTES = 64L * 1024 * 1024
    const val DEFAULT_READ_BUFFER_BYTES = 16 * 1024

    fun consume(
        input: InputStream,
        processor: SabrUmpResponseProcessor,
        maxResponseBytes: Long = DEFAULT_MAX_RESPONSE_BYTES,
        readBufferBytes: Int = DEFAULT_READ_BUFFER_BYTES,
        isCancelled: () -> Boolean = { false },
        onSegment: ((CompletedSabrSegment) -> Unit)? = null
    ): SabrStreamPumpResult {
        require(maxResponseBytes > 0L) { "maxResponseBytes must be positive" }
        require(readBufferBytes in 1..256 * 1024) { "readBufferBytes must be between 1 and 256 KiB" }
        val segments = ArrayList<CompletedSabrSegment>()
        val controls = ArrayList<DecodedUmpPart>()
        val buffer = ByteArray(readBufferBytes)
        var total = 0L
        while (true) {
            if (isCancelled()) throw java.io.InterruptedIOException("SABR response read was cancelled")
            val count = input.read(buffer)
            if (count < 0) break
            if (count == 0) continue
            require(total <= maxResponseBytes - count.toLong()) {
                "SABR response exceeds configured byte limit"
            }
            total += count
            val batch = processor.feed(buffer.copyOf(count))
            if (onSegment == null) segments.addAll(batch.completedSegments)
            else batch.completedSegments.forEach(onSegment)
            controls.addAll(batch.controlParts)
        }
        if (isCancelled()) throw java.io.InterruptedIOException("SABR response read was cancelled")
        processor.finish()
        return SabrStreamPumpResult(segments.toList(), controls.toList(), total)
    }
}
