package app.vidxtube.core.player

/**
 * Guards the single-item look-ahead window used by Swarlyx's service-owned
 * Media3 playlist. Only canonical YouTube identities and HTTPS stream
 * URLs are eligible; a successor must not duplicate the active item.
 */
object AudioSuccessorPolicy {
    private val canonicalMediaId = Regex("^[A-Za-z0-9_-]{11}$")
    const val PREFETCH_MAX_AGE_MS: Long = 15 * 60 * 1_000L

    fun isEligible(mediaId: String?, uri: String?, currentMediaId: String?): Boolean {
        val id = mediaId?.takeIf(canonicalMediaId::matches) ?: return false
        val stream = uri?.takeIf(String::isNotBlank) ?: return false
        val parsed = runCatching { java.net.URI(stream) }.getOrNull() ?: return false
        val secureHttpStream = parsed.scheme.equals("https", ignoreCase = true) &&
            !parsed.host.isNullOrBlank() && parsed.rawUserInfo == null
        return secureHttpStream && id != currentMediaId
    }

    /** Reuse a prefetched successor only while its source track and stream are unchanged. */
    fun isCacheReusable(
        cachedSourceMediaId: String?,
        cachedSourceStreamUrl: String?,
        cachedNextMediaId: String?,
        currentMediaId: String?,
        currentStreamUrl: String?,
        nextMediaId: String?,
        cachedAtElapsedRealtimeMs: Long,
        nowElapsedRealtimeMs: Long
    ): Boolean =
        !cachedSourceMediaId.isNullOrBlank() &&
            !cachedSourceStreamUrl.isNullOrBlank() &&
            !cachedNextMediaId.isNullOrBlank() &&
            cachedSourceMediaId == currentMediaId &&
            cachedSourceStreamUrl == currentStreamUrl &&
            cachedNextMediaId == nextMediaId &&
            nowElapsedRealtimeMs >= cachedAtElapsedRealtimeMs &&
            nowElapsedRealtimeMs - cachedAtElapsedRealtimeMs <= PREFETCH_MAX_AGE_MS

    fun insertIndex(currentIndex: Int, mediaItemCount: Int): Int? =
        if (currentIndex >= 0 && currentIndex < mediaItemCount) currentIndex + 1 else null
}
