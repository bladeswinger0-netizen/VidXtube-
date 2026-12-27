package app.vidxtube.core.sabr.session

import java.net.URI
import java.util.Locale

/**
 * Transport contract verified against the upstream SABR client:
 * protobuf POST body, application/vnd.yt-ump response, and rn query counter.
 *
 * This is deliberately a request-description/response-validation layer. It does
 * not open sockets, follow HTTP redirects, attach credentials, or mint tokens.
 */
class SabrTransportRequest private constructor(
    val url: String,
    val method: String,
    val headers: Map<String, String>,
    body: ByteArray
) {
    private val bodyBytes = body.copyOf()
    fun bodyCopy(): ByteArray = bodyBytes.copyOf()

    companion object {
        internal fun create(url: String, body: ByteArray): SabrTransportRequest =
            SabrTransportRequest(
                url = url,
                method = "POST",
                headers = linkedMapOf(
                    "content-type" to SabrTransportContract.REQUEST_CONTENT_TYPE,
                    "accept" to SabrTransportContract.RESPONSE_CONTENT_TYPE,
                    "accept-encoding" to "identity"
                ),
                body = body
            )
    }
}

object SabrTransportContract {
    const val REQUEST_CONTENT_TYPE = "application/x-protobuf"
    const val RESPONSE_CONTENT_TYPE = "application/vnd.yt-ump"
    const val DEFAULT_MAX_REQUEST_BYTES = 1024 * 1024

    /**
     * Builds the upstream request envelope. The request number is carried as
     * the `rn` query parameter; it is distinct from UMP RequestIdentifier.
     * Existing rn entries are replaced without decoding or rewriting other
     * signed query parameters.
     */
    fun buildRequest(
        streamingUrl: String,
        requestNumber: Long,
        protobufBody: ByteArray,
        maxRequestBytes: Int = DEFAULT_MAX_REQUEST_BYTES
    ): SabrTransportRequest {
        require(requestNumber >= 0) { "requestNumber must not be negative" }
        require(maxRequestBytes in 1..DEFAULT_MAX_REQUEST_BYTES) { "Invalid request size limit" }
        require(protobufBody.isNotEmpty()) { "SABR protobuf request body must not be empty" }
        require(protobufBody.size <= maxRequestBytes) { "SABR request body exceeds configured limit" }

        val uri = parseHttpUri(streamingUrl)
        require(uri.rawFragment == null) { "Streaming URL fragment is not permitted" }
        val raw = uri.toASCIIString()
        val base = raw.substringBefore('#')
        val queryIndex = base.indexOf('?')
        val pathPart = if (queryIndex >= 0) base.substring(0, queryIndex) else base
        val rawQuery = if (queryIndex >= 0) base.substring(queryIndex + 1) else null
        val retained = rawQuery
            ?.split('&')
            ?.filterNot { it.substringBefore('=') == "rn" }
            ?.filter { it.isNotEmpty() }
            .orEmpty()
        val query = (retained + "rn=$requestNumber").joinToString("&")
        return SabrTransportRequest.create("$pathPart?$query", protobufBody)
    }

    /** Rejects HTTP redirects; only an authorized UMP redirect may change endpoint. */
    fun validateResponse(statusCode: Int, contentType: String?) {
        require(statusCode !in 300..399) {
            "HTTP redirect is not followed by the SABR transport contract"
        }
        require(statusCode in 200..299) { "SABR server returned HTTP $statusCode" }
        val mediaType = contentType
            ?.substringBefore(';')
            ?.trim()
            ?.lowercase(Locale.ROOT)
        require(mediaType == RESPONSE_CONTENT_TYPE) {
            "Unexpected SABR response content type"
        }
    }

    private fun parseHttpUri(value: String): URI {
        val uri = try { URI(value) } catch (error: Exception) {
            throw IllegalArgumentException("Invalid SABR streaming URL", error)
        }
        require(uri.scheme.equals("http", true) || uri.scheme.equals("https", true)) {
            "SABR streaming URL must use HTTP or HTTPS"
        }
        require(!uri.host.isNullOrBlank()) { "SABR streaming URL host is invalid" }
        require(uri.rawUserInfo == null) { "SABR streaming URL user-info is not permitted" }
        return uri
    }
}

/**
 * Single-flight request generation gate. A replacement request invalidates
 * callbacks from the previous request; cancellation invalidates the current
 * ticket immediately. It does not itself cancel an HTTP call.
 */
class SabrRequestGenerationGate {
    data class Ticket(val requestNumber: Long, val generation: Long)
    data class Snapshot(
        val nextRequestNumber: Long,
        val activeRequestNumber: Long?,
        val generation: Long
    )

    private var nextRequestNumber = 0L
    private var generation = 0L
    private var active: Ticket? = null

    @Synchronized
    fun beginRequest(): Ticket {
        check(nextRequestNumber < Long.MAX_VALUE) { "SABR request number exhausted" }
        check(generation < Long.MAX_VALUE) { "SABR request generation exhausted" }
        val ticket = Ticket(nextRequestNumber++, ++generation)
        active = ticket
        return ticket
    }

    @Synchronized
    fun isCurrent(ticket: Ticket): Boolean = active == ticket

    @Synchronized
    fun complete(ticket: Ticket): Boolean {
        if (active != ticket) return false
        active = null
        return true
    }

    @Synchronized
    fun cancel(ticket: Ticket): Boolean {
        if (active != ticket) return false
        active = null
        generation++
        return true
    }

    /** Invalidates every ticket from the prior generation without resetting request numbering. */
    @Synchronized
    fun invalidateGeneration(): Long {
        check(active == null) { "Cannot reload while a SABR transport request is active" }
        check(generation < Long.MAX_VALUE) { "SABR request generation exhausted" }
        generation++
        return generation
    }

    @Synchronized
    fun snapshot(): Snapshot = Snapshot(nextRequestNumber, active?.requestNumber, generation)

    @Synchronized
    fun clear() {
        active = null
        nextRequestNumber = 0L
        generation++
    }
}
