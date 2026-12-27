package app.vidxtube.core.extractor

import app.vidxtube.core.network.HttpClientProvider
import app.vidxtube.core.network.HttpRequestHeaderPolicy
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response as NewPipeResponse

class NewPipeOkHttpDownloader : Downloader() {

    override fun execute(request: Request): NewPipeResponse {
        val method = request.httpMethod().uppercase()
        val bodyBytes = request.dataToSend()

        val body = when (method) {
            "GET", "HEAD" -> null
            else -> bodyBytes?.toRequestBody()
        }

        val builder = okhttp3.Request.Builder()
            .url(request.url())
            .method(method, body)

        request.headers().forEach { (name, values) ->
            values.forEach { value -> builder.addHeader(name, value) }
        }
        val suppliedNames = request.headers().keys
        HttpRequestHeaderPolicy.withYouTubeDefaults(emptyMap()).forEach { (name, value) ->
            if (suppliedNames.none { it.equals(name, ignoreCase = true) }) {
                builder.header(name, value)
            }
        }

        HttpClientProvider.client.newCall(builder.build()).execute().use {
            val responseBody = it.body?.string().orEmpty()

            return NewPipeResponse(
                it.code,
                it.message,
                it.headers.toMultimap(),
                responseBody,
                it.request.url.toString()
            )
        }
    }
}
