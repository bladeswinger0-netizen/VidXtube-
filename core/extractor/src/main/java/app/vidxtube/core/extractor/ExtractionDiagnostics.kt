package app.vidxtube.core.extractor

/**
 * Keeps extractor failures useful without persisting signed URLs or credentials.
 */
internal object ExtractionDiagnostics {
    private val urlPattern = Regex("""https?://[^\s"'<>]+""", RegexOption.IGNORE_CASE)
    private val secretPattern = Regex(
        """(?i)(authorization|cookie|set-cookie|token|key|signature|sig|po_token)=([^&\s,;]+)"""
    )
    private val authorizationPattern = Regex("""(?i)(authorization\s*:\s*bearer\s+)\S+""")
    private val cookieHeaderPattern = Regex("""(?i)((?:set-cookie|cookie)\s*:\s*)[^\r\n]+""")

    fun safeMessage(error: Throwable): String {
        val raw = error.message?.takeIf { it.isNotBlank() } ?: error.javaClass.simpleName
        val withoutUrls = urlPattern.replace(raw) { match ->
            runCatching {
                val uri = java.net.URI(match.value)
                "${uri.scheme}://${uri.host ?: "redacted"}"
            }.getOrDefault("[url redacted]")
        }
        return cookieHeaderPattern.replace(
            authorizationPattern.replace(
                secretPattern.replace(withoutUrls, "$1=[redacted]"),
                "$1[redacted]"
            ),
            "$1[redacted]"
        ).replace(Regex("""\s+"""), " ").take(240)
    }
}
