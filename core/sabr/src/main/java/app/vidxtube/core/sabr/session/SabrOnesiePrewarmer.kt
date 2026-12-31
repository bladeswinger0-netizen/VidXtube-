package app.vidxtube.core.sabr.session

import java.io.Closeable
import java.net.URI
import java.util.Locale
import java.util.concurrent.TimeUnit
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Best-effort connection prewarming for a server-advertised Onesie URL.
 *
 * This does not mint tokens, replay browser credentials, follow redirects, or
 * bypass access controls. Only HTTPS googlevideo hosts are eligible. The
 * operation is deliberately bounded and its result never blocks playback.
 */
class SabrOnesiePrewarmer(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .followRedirects(false)
        .followSslRedirects(false)
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(3, TimeUnit.SECONDS)
        .callTimeout(4, TimeUnit.SECONDS)
        .build()
) : Closeable {
    init {
        require(!client.followRedirects && !client.followSslRedirects) {
            "Onesie prewarmer must not follow redirects"
        }
    }

    /**
     * Queues a bounded HEAD request without waiting for the network. A true result
     * means only that the request was accepted by OkHttp, never that auth succeeded.
     */
    fun prewarmAsync(advertisedUrl: String): Boolean {
        if (!isEligible(advertisedUrl)) return false
        val request = Request.Builder()
            .url(advertisedUrl)
            .head()
            .header("Accept", "*/*")
            .build()
        return try {
            client.newCall(request).enqueue(object : Callback {
                override fun onFailure(call: Call, error: java.io.IOException) = Unit
                override fun onResponse(call: Call, response: okhttp3.Response) {
                    response.close()
                }
            })
            true
        } catch (_: Exception) {
            false
        }
    }

    /** Synchronous diagnostic helper; playback code must use [prewarmAsync]. */
    fun prewarm(advertisedUrl: String): Boolean {
        if (!isEligible(advertisedUrl)) return false
        val request = Request.Builder()
            .url(advertisedUrl)
            .head()
            .header("Accept", "*/*")
            .build()
        return try {
            client.newCall(request).execute().use { response -> response.code in 200..499 }
        } catch (_: Exception) {
            false
        }
    }

    internal fun isEligible(value: String): Boolean = runCatching {
        val uri = URI(value)
        val host = uri.host?.lowercase(Locale.ROOT).orEmpty()
        uri.scheme.equals("https", true) &&
            (host == "googlevideo.com" || host.endsWith(".googlevideo.com")) &&
            (uri.port == -1 || uri.port == 443) &&
            uri.rawUserInfo == null && uri.rawFragment == null &&
            value.length <= MAX_URL_CHARS
    }.getOrDefault(false)

    override fun close() {
        client.dispatcher.cancelAll()
        client.connectionPool.evictAll()
        client.cache?.close()
    }

    companion object {
        private const val MAX_URL_CHARS = 8 * 1024
    }
}
