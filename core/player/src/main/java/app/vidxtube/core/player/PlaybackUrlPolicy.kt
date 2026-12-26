package app.vidxtube.core.player

import java.net.URI
import java.util.Locale

/**
 * Accepts only well-formed HTTPS resource URLs without embedded credentials
 * or local-network hostnames. Media redirects remain same-protocol as well.
 */
object PlaybackUrlPolicy {
    fun isSecureHttpsUrl(value: String?): Boolean {
        val candidate = value?.trim()
            ?.takeIf { it.isNotEmpty() && it.length <= 16_384 }
            ?: return false
        val uri = runCatching { URI(candidate) }.getOrNull() ?: return false
        val host = uri.host?.lowercase(Locale.ROOT) ?: return false
        return uri.scheme.equals("https", ignoreCase = true) &&
            uri.rawUserInfo == null &&
            uri.port in -1..65_535 &&
            host != "localhost" &&
            !host.endsWith(".localhost") &&
            !host.endsWith(".local")
    }
}
