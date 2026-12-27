package app.vidxtube.core.network

/**
 * Keeps the request identity used during extraction aligned with the identity
 * used by Media3 when opening the returned stream URLs.
 * Provider-supplied values always win; defaults are added only when absent.
 */
object HttpRequestHeaderPolicy {
    const val DEFAULT_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/120.0 Mobile Safari/537.36"

    private val youtubeDefaults = linkedMapOf(
        "User-Agent" to DEFAULT_USER_AGENT,
        "Referer" to "https://www.youtube.com/",
        "Origin" to "https://www.youtube.com"
    )

    fun withYouTubeDefaults(headers: Map<String, String>): Map<String, String> {
        val merged = linkedMapOf<String, String>()
        youtubeDefaults.forEach { (name, value) ->
            if (headers.keys.none { it.equals(name, ignoreCase = true) }) merged[name] = value
        }
        headers.forEach { (name, value) ->
            if (name.isNotBlank() && value.isNotBlank()) {
                val existing = merged.keys.firstOrNull { it.equals(name, ignoreCase = true) }
                if (existing != null) merged.remove(existing)
                merged[name] = value
            }
        }
        return merged
    }
}
