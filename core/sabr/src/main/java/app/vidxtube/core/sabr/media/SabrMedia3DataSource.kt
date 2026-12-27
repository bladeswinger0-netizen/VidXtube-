package app.vidxtube.core.sabr.media

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import java.io.IOException

/**
 * Media3 DataSource reading completed UMP segments from a live bounded pipe.
 * A session owner must feed the same pipe before or while this source is read.
 */
@UnstableApi
class SabrMedia3DataSource(
    private val pipe: SabrSegmentPipe
) : BaseDataSource(true) {
    private var opened = false
    private var uri: Uri? = null
    private var current: CompletedSabrSegment? = null
    private var offset = 0

    override fun open(dataSpec: DataSpec): Long {
        check(!opened) { "SABR DataSource is already open" }
        pipe.attachConsumer()
        uri = dataSpec.uri
        transferInitializing(dataSpec)
        transferStarted(dataSpec)
        opened = true
        return C.LENGTH_UNSET.toLong()
    }

    @Throws(IOException::class)
    override fun read(buffer: ByteArray, bufferOffset: Int, length: Int): Int {
        if (length == 0) return 0
        check(opened) { "SABR DataSource is not open" }
        while (current == null || offset >= current!!.data.size) {
            current?.let(pipe::release)
            current = null
            offset = 0
            val next = try {
                pipe.takeForConsumer()
            } catch (error: InterruptedException) {
                Thread.currentThread().interrupt()
                throw IOException("Interrupted while waiting for SABR media", error)
            }
            if (next == null) return C.RESULT_END_OF_INPUT
            current = next
            if (next.data.isEmpty()) continue
        }
        val active = current!!
        val count = minOf(length, active.data.size - offset)
        System.arraycopy(active.data, offset, buffer, bufferOffset, count)
        offset += count
        bytesTransferred(count)
        return count
    }

    override fun getUri(): Uri? = uri

    override fun getResponseHeaders(): Map<String, List<String>> = emptyMap()

    override fun close() {
        if (!opened) return
        current?.let(pipe::release)
        current = null
        offset = 0
        opened = false
        uri = null
        pipe.detachConsumer()
        transferEnded()
    }

    @UnstableApi
    class Factory(private val pipeFactory: () -> SabrSegmentPipe) : DataSource.Factory {
        override fun createDataSource(): DataSource = SabrMedia3DataSource(pipeFactory())
    }
}
