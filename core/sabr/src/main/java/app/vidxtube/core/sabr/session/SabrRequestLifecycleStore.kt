package app.vidxtube.core.sabr.session

import app.vidxtube.core.sabr.protocol.RequestIdentifierMetadata
import app.vidxtube.core.sabr.protocol.SabrRedirectMetadata
import java.net.URI
import java.util.Locale

/**
 * Passive request-lifecycle metadata. Request identifiers are sensitive opaque
 * tokens: this store retains only their presence and encoded length. Redirects
 * are reduced to origin metadata; path, query, fragment and user-info are never
 * retained. This class never follows redirects or cancels requests.
 */
class SabrRequestLifecycleStore {
    enum class RedirectReview {
        SAME_ORIGIN_REVIEW_REQUIRED,
        ALLOWLISTED_HOST_REVIEW_REQUIRED,
        EXPLICIT_AUTHORIZATION_REQUIRED
    }

    data class RedirectSnapshot(
        val scheme: String,
        val host: String,
        val port: Int,
        val review: RedirectReview
    )

    data class Snapshot(
        val hasRequestIdentifier: Boolean,
        val requestIdentifierUtf8Bytes: Int?,
        val redirect: RedirectSnapshot?
    )

    private var hasRequestIdentifier = false
    private var requestIdentifierUtf8Bytes: Int? = null
    private var redirect: RedirectSnapshot? = null

    @Synchronized
    fun acceptRequestIdentifier(metadata: RequestIdentifierMetadata) {
        val token = metadata.token ?: return
        val byteCount = token.toByteArray(Charsets.UTF_8).size
        require(byteCount <= MAX_REQUEST_IDENTIFIER_BYTES) {
            "Request identifier exceeds size limit"
        }
        // Never retain the token itself. It is not yet safe to forward or persist.
        hasRequestIdentifier = token.isNotEmpty()
        requestIdentifierUtf8Bytes = if (token.isNotEmpty()) byteCount else null
    }

    @Synchronized
    fun acceptRedirect(
        metadata: SabrRedirectMetadata,
        currentStreamingUrl: String?,
        allowedHosts: Set<String> = emptySet()
    ) {
        val target = parseHttpUri(metadata.url)
        val targetHost = normalizeHost(requireNotNull(target.host))
        val current = currentStreamingUrl?.let(::parseHttpUri)
        val review = when {
            current != null && sameOrigin(current, target) ->
                RedirectReview.SAME_ORIGIN_REVIEW_REQUIRED
            allowedHosts.any { normalizeHost(it) == targetHost } ->
                RedirectReview.ALLOWLISTED_HOST_REVIEW_REQUIRED
            else -> RedirectReview.EXPLICIT_AUTHORIZATION_REQUIRED
        }
        // Intentionally omit path/query/fragment: redirect URLs may contain
        // signed or session-bearing parameters and are not transport commands.
        redirect = RedirectSnapshot(
            scheme = target.scheme.lowercase(Locale.ROOT),
            host = targetHost,
            port = effectivePort(target),
            review = review
        )
    }

    @Synchronized
    fun snapshot(): Snapshot = Snapshot(
        hasRequestIdentifier,
        requestIdentifierUtf8Bytes,
        redirect
    )

    @Synchronized
    fun clear() {
        hasRequestIdentifier = false
        requestIdentifierUtf8Bytes = null
        redirect = null
    }

    private fun parseHttpUri(value: String): URI {
        val uri = try { URI(value) } catch (error: Exception) {
            throw IllegalArgumentException("Invalid SABR lifecycle URL", error)
        }
        require(uri.scheme.equals("http", true) || uri.scheme.equals("https", true)) {
            "SABR lifecycle URL must use HTTP or HTTPS"
        }
        require(!uri.host.isNullOrBlank()) { "SABR lifecycle URL host is invalid" }
        require(uri.rawUserInfo == null) { "SABR lifecycle URL user-info is not permitted" }
        return uri
    }

    private fun normalizeHost(host: String): String =
        host.trim().trimEnd('.').lowercase(Locale.ROOT).also {
            require(it.isNotEmpty() && it.length <= MAX_HOST_CHARS) { "Invalid redirect host" }
        }

    private fun effectivePort(uri: URI): Int =
        if (uri.port >= 0) uri.port else if (uri.scheme.equals("https", true)) 443 else 80

    private fun sameOrigin(left: URI, right: URI): Boolean =
        left.scheme.equals(right.scheme, true) &&
            normalizeHost(requireNotNull(left.host)) == normalizeHost(requireNotNull(right.host)) &&
            effectivePort(left) == effectivePort(right)

    companion object {
        const val MAX_REQUEST_IDENTIFIER_BYTES = 8 * 1024
        const val MAX_HOST_CHARS = 253
    }
}
