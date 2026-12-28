package app.vidxtube.core.player

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.MediaType.Companion.toMediaType
import okio.BufferedSource

/** Uncached SABR transport preserving protobuf POST bodies and response headers. */
@androidx.media3.common.util.UnstableApi
internal class SabrOkHttpDataSource(
    private val client: OkHttpClient,
    private val defaultHeaders: Map<String, String>
) : DataSource {
    private val listeners = CopyOnWriteArrayList<TransferListener>()
    private var call: okhttp3.Call? = null
    private var response: okhttp3.Response? = null
    private var bodySource: BufferedSource? = null
    private var openedSpec: DataSpec? = null
    private var transferStarted = false

    override fun addTransferListener(transferListener: TransferListener) {
        listeners.addIfAbsent(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        check(response == null) { "SABR data source is already open" }
        require(dataSpec.httpMethod == DataSpec.HTTP_METHOD_POST) { "SABR transport accepts POST requests only" }
        listeners.forEach { it.onTransferInitializing(this, dataSpec, true) }
        val requestBuilder = Request.Builder().url(dataSpec.uri.toString())
        (defaultHeaders + dataSpec.httpRequestHeaders).forEach { (name, value) ->
            requestBuilder.header(name, value)
        }
        val contentType = dataSpec.httpRequestHeaders.entries.firstOrNull {
            it.key.equals("Content-Type", ignoreCase = true)
        }?.value?.toMediaType()
        val requestBody = (dataSpec.httpBody ?: ByteArray(0)).toRequestBody(contentType)
        val activeCall = client.newCall(requestBuilder.post(requestBody).build())
        call = activeCall
        openedSpec = dataSpec
        try {
            val activeResponse = activeCall.execute()
            response = activeResponse
            if (!activeResponse.isSuccessful) {
                val status = activeResponse.code
                activeResponse.close()
                response = null
                throw IOException("SABR transport rejected HTTP status $status")
            }
            val body = activeResponse.body ?: throw IOException("SABR transport returned no response body")
            bodySource = body.source()
            transferStarted = true
            listeners.forEach { it.onTransferStart(this, dataSpec, true) }
            return body.contentLength()
        } catch (error: IOException) {
            activeCall.cancel()
            call = null
            response?.close()
            response = null
            bodySource = null
            openedSpec = null
            throw error
        }
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        val source = bodySource ?: throw IOException("SABR transport is not open")
        val count = source.read(buffer, offset, length)
        if (count == -1) return C.RESULT_END_OF_INPUT
        if (count > 0) openedSpec?.let { spec ->
            listeners.forEach { it.onBytesTransferred(this, spec, true, count) }
        }
        return count
    }

    override fun getUri(): Uri? = response?.request?.url?.toString()?.let(Uri::parse)
    override fun getResponseHeaders(): Map<String, List<String>> = response?.headers?.toMultimap() ?: emptyMap()

    override fun close() {
        val spec = openedSpec
        call?.cancel()
        call = null
        bodySource = null
        response?.close()
        response = null
        openedSpec = null
        if (transferStarted && spec != null) listeners.forEach { it.onTransferEnd(this, spec, true) }
        transferStarted = false
    }

    internal class Factory(defaultHeaders: Map<String, String> = emptyMap()) : DataSource.Factory {
        private val headers = defaultHeaders.toMap()
        private val client = OkHttpClient.Builder()
            .followRedirects(false)
            .followSslRedirects(false)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .callTimeout(30, TimeUnit.SECONDS)
            .build()

        override fun createDataSource(): DataSource = SabrOkHttpDataSource(client, headers)
    }
}
