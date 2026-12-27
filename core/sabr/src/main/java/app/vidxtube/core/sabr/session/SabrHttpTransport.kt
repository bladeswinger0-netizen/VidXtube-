package app.vidxtube.core.sabr.session

import app.vidxtube.core.sabr.media.SabrUmpResponseProcessor
import app.vidxtube.core.sabr.media.CompletedSabrSegment
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

data class SabrHttpResponse(
    val statusCode: Int,
    val contentType: String,
    val stream: SabrStreamPumpResult
)

/** Cancellable OkHttp adapter for the validated SABR request contract. */
class SabrHttpTransport(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .followRedirects(false)
        .followSslRedirects(false)
        .build(),
    private val maxResponseBytes: Long = SabrResponseStreamPump.DEFAULT_MAX_RESPONSE_BYTES
) {
    init {
        require(!client.followRedirects && !client.followSslRedirects) {
            "SABR transport requires automatic HTTP redirects to be disabled"
        }
        require(maxResponseBytes > 0L) { "maxResponseBytes must be positive" }
    }

    suspend fun execute(
        request: SabrTransportRequest,
        processor: SabrUmpResponseProcessor,
        onSegment: ((CompletedSabrSegment) -> Unit)? = null
    ): SabrHttpResponse = suspendCancellableCoroutine { continuation ->
        val ticket = processor.beginTransportRequest()
        val cancelled = AtomicBoolean(false)
        val body = request.bodyCopy().toRequestBody(
            SabrTransportContract.REQUEST_CONTENT_TYPE.toMediaType()
        )
        val builder = Request.Builder().url(request.url).post(body)
        request.headers.forEach { (name, value) -> builder.header(name, value) }
        val call = client.newCall(builder.build())

        continuation.invokeOnCancellation {
            cancelled.set(true)
            call.cancel()
            processor.abortTransportRequest(ticket)
        }

        call.enqueue(object : Callback {
            override fun onFailure(call: Call, error: IOException) {
                processor.cancelTransportRequest(ticket)
                if (continuation.isActive) continuation.resumeWith(Result.failure(error))
            }

            override fun onResponse(call: Call, response: okhttp3.Response) {
                response.use { http ->
                    try {
                        if (cancelled.get() || !continuation.isActive) return
                        val contentType = http.header("Content-Type")
                        SabrTransportContract.validateResponse(http.code, contentType)
                        val responseBody = http.body ?: throw IOException("SABR response body is empty")
                        val declaredLength = responseBody.contentLength()
                        require(declaredLength < 0L || declaredLength <= maxResponseBytes) {
                            "SABR response exceeds configured byte limit"
                        }
                        val stream = responseBody.byteStream().use { input ->
                            SabrResponseStreamPump.consume(
                                input = input,
                                processor = processor,
                                maxResponseBytes = maxResponseBytes,
                                isCancelled = {
                                    cancelled.get() || !continuation.isActive || call.isCanceled()
                                },
                                onSegment = onSegment
                            )
                        }
                        check(!cancelled.get() && continuation.isActive) {
                            "SABR request was cancelled"
                        }
                        check(processor.completeTransportRequest(ticket)) {
                            "SABR response belongs to a stale request generation"
                        }
                        if (continuation.isActive) {
                            continuation.resumeWith(Result.success(
                                SabrHttpResponse(http.code, contentType.orEmpty(), stream)
                            ))
                        }
                    } catch (error: Exception) {
                        processor.cancelTransportRequest(ticket)
                        if (continuation.isActive) continuation.resumeWith(Result.failure(error))
                    }
                }
            }
        })
    }
}
