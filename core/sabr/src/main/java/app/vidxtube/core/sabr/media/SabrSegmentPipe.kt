package app.vidxtube.core.sabr.media

import app.vidxtube.core.sabr.protocol.SabrFormatId
import java.io.IOException

/** Bounded single-consumer handoff from the UMP parser to a Media3 loader. */
class SabrSegmentPipe(
    private val formatId: SabrFormatId? = null,
    private val maxBufferedBytes: Long = DEFAULT_MAX_BUFFERED_BYTES,
    private val maxQueuedSegments: Int = DEFAULT_MAX_QUEUED_SEGMENTS
) {
    private val queue = ArrayDeque<CompletedSabrSegment>()
    private var queuedBytes = 0L
    private var inFlightBytes = 0L
    private var terminal = false
    private var terminalError: IOException? = null
    private var consumerAttached = false
    private var cancelled = false

    init { require(maxBufferedBytes > 0L); require(maxQueuedSegments > 0) }

    @Synchronized
    @Throws(IOException::class, InterruptedException::class)
    fun offer(segment: CompletedSabrSegment, isCancelled: () -> Boolean = { false }): Boolean {
        if (formatId != null) {
            val actual = segment.header.formatId ?: return false
            if (formatId.itag != null && actual.itag != formatId.itag) return false
            if (formatId.itag == null && actual != formatId) return false
        }
        val size = segment.data.size.toLong()
        require(size <= MAX_SINGLE_SEGMENT_BYTES) { "SABR segment exceeds the pipe hard limit" }
        while (true) {
            ensureWritable()
            if (isCancelled()) throw IOException("SABR segment handoff was cancelled")
            val occupied = queuedBytes + inFlightBytes
            val byteRoom = occupied == 0L || (size <= maxBufferedBytes && occupied <= maxBufferedBytes - size)
            if (byteRoom && queue.size < maxQueuedSegments) {
                queue.addLast(segment)
                queuedBytes += size
                (this as java.lang.Object).notifyAll()
                return true
            }
            (this as java.lang.Object).wait(WAIT_SLICE_MS)
        }
    }

    @Synchronized
    @Throws(IOException::class, InterruptedException::class)
    fun take(): CompletedSabrSegment? {
        while (queue.isEmpty() && !terminal && !cancelled) (this as java.lang.Object).wait()
        if (cancelled) throw IOException("SABR media pipe was cancelled")
        if (queue.isNotEmpty()) {
            val segment = queue.removeFirst()
            queuedBytes -= segment.data.size.toLong()
            inFlightBytes += segment.data.size.toLong()
            (this as java.lang.Object).notifyAll()
            return segment
        }
        terminalError?.let { throw IOException("SABR media producer failed", it) }
        return null
    }

    /** Waits for media while this pipe has an attached Media3 consumer. */
    @Synchronized
    @Throws(IOException::class, InterruptedException::class)
    fun takeForConsumer(): CompletedSabrSegment? {
        while (queue.isEmpty() && !terminal && !cancelled && consumerAttached) {
            (this as java.lang.Object).wait()
        }
        if (!consumerAttached && !cancelled) {
            throw IOException("SABR media pipe consumer was detached")
        }
        return take()
    }

    @Synchronized fun release(segment: CompletedSabrSegment) {
        inFlightBytes = (inFlightBytes - segment.data.size.toLong()).coerceAtLeast(0L)
        (this as java.lang.Object).notifyAll()
    }

    @Synchronized fun finish() {
        if (!terminal && !cancelled) { terminal = true; (this as java.lang.Object).notifyAll() }
    }

    @Synchronized fun fail(error: Throwable) {
        if (!terminal && !cancelled) {
            terminalError = if (error is IOException) error else IOException("SABR media producer failed", error)
            terminal = true
            (this as java.lang.Object).notifyAll()
        }
    }

    @Synchronized fun cancel() {
        cancelled = true
        queue.clear()
        queuedBytes = 0L
        inFlightBytes = 0L
        (this as java.lang.Object).notifyAll()
    }

    @Synchronized fun attachConsumer() {
        check(!cancelled) { "SABR media pipe was cancelled" }
        check(!consumerAttached) { "SABR media pipe supports exactly one active consumer" }
        consumerAttached = true
        (this as java.lang.Object).notifyAll()
    }

    /** Detaches a Media3 DataSource without destroying queued session data. */
    @Synchronized fun detachConsumer() {
        consumerAttached = false
        (this as java.lang.Object).notifyAll()
    }

    @Synchronized fun bufferedByteCount(): Long = queuedBytes + inFlightBytes
    @Synchronized fun queuedSegmentCount(): Int = queue.size

    private fun ensureWritable() {
        if (cancelled) throw IOException("SABR media pipe was cancelled")
        if (terminal) throw IOException("SABR media pipe is already closed")
    }

    companion object {
        const val DEFAULT_MAX_BUFFERED_BYTES = 32L * 1024 * 1024
        const val DEFAULT_MAX_QUEUED_SEGMENTS = 4
        const val MAX_SINGLE_SEGMENT_BYTES = 16L * 1024 * 1024
        private const val WAIT_SLICE_MS = 100L
    }
}
