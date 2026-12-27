package app.vidxtube.core.player

import java.net.URI
import java.security.MessageDigest

/** Stable cache key that excludes expiring signature/token query parameters. */
internal object PlaybackCacheKey {
    private val representationParameters = setOf("itag", "mime", "source", "clen", "dur", "lmt")

    fun fromUri(raw: String): String {
        val uri = URI(raw)
        require(uri.scheme == "https" || uri.scheme == "http")
        require(!uri.host.isNullOrBlank())
        val safeQuery = uri.rawQuery.orEmpty().split('&').mapNotNull { pair ->
            val name = pair.substringBefore('=')
            if (name.lowercase() in representationParameters) pair else null
        }.sorted().joinToString("&")
        val canonical = buildString {
            append(uri.scheme.lowercase()).append("://").append(uri.host.lowercase())
            if (uri.port >= 0) append(':').append(uri.port)
            append(uri.rawPath.orEmpty())
            if (safeQuery.isNotEmpty()) append('?').append(safeQuery)
        }
        return MessageDigest.getInstance("SHA-256")
            .digest(canonical.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
    }
}
