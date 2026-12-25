package app.vidxtube.core.player

/** Filters extractor-supplied request headers before passing them to Media3's HTTP stack. */
object HttpRequestHeaderPolicy {
    private val headerName = Regex("^[!#$%&'*+.^_`|~0-9A-Za-z-]+$")
    private val hopByHopOrFraming = setOf(
        "connection", "content-length", "host", "keep-alive",
        "proxy-connection", "te", "trailer", "transfer-encoding", "upgrade"
    )

    fun isSafe(name: String, value: String): Boolean =
        name.length in 1..128 &&
            headerName.matches(name) &&
            !name.lowercase(java.util.Locale.ROOT).startsWith("proxy-") &&
            name.lowercase(java.util.Locale.ROOT) !in hopByHopOrFraming &&
            value.isNotBlank() &&
            value.length <= 4_096 &&
            value.none { it == '\\r' || it == '\\n' || it == '\\u0000' }

    fun filter(headers: Map<String, String>): Map<String, String> =
        headers.entries.filter { (name, value) -> isSafe(name, value) }
            .associateTo(linkedMapOf()) { it.key to it.value }
}
