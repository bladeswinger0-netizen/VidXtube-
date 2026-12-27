package app.vidxtube.core.player

/**
 * Guards the single-item look-ahead window used by Swarlyx's service-owned
 * Media3 playlist. Only canonical YouTube identities and HTTPS stream
 * URLs are eligible; a successor must not duplicate the active item.
 */
object AudioSuccessorPolicy {
    private val canonicalMediaId = Regex("^[A-Za-z0-9_-]{11}$")

    fun isEligible(mediaId: String?, uri: String?, currentMediaId: String?): Boolean {
        val id = mediaId?.takeIf(canonicalMediaId::matches) ?: return false
        val stream = uri?.takeIf {
            it.startsWith("https://")
        } ?: return false
        return stream.isNotBlank() && id != currentMediaId
    }

    /** True only when the service-owned next item is the exact queue target. */
    fun matchesPreparedSuccessor(expectedMediaId: String?, preparedMediaId: String?): Boolean {
        val expected = expectedMediaId?.takeIf(canonicalMediaId::matches) ?: return false
        return expected == preparedMediaId
    }

    fun insertIndex(currentIndex: Int, mediaItemCount: Int): Int? =
        if (currentIndex >= 0 && currentIndex < mediaItemCount) currentIndex + 1 else null
}
