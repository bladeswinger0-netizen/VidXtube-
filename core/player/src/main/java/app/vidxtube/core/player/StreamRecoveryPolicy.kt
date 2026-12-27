package app.vidxtube.core.player

/**
 * Keeps automatic stream recovery bounded per media item.
 * Attempt 1 is a fresh extraction; at most two alternate-rendition attempts follow.
 */
object StreamRecoveryPolicy {
    const val MAX_ATTEMPTS_PER_ITEM = 3
    const val INITIAL_REFRESH_ATTEMPT = 1

    fun canStartFreshExtraction(currentAttemptCount: Int): Boolean = currentAttemptCount == 0

    /** Returns the next fallback attempt number, or null when the budget is exhausted. */
    fun nextFallbackAttemptCount(currentAttemptCount: Int, fallbackAvailable: Boolean): Int? {
        if (!fallbackAvailable) return null
        if (currentAttemptCount !in INITIAL_REFRESH_ATTEMPT until MAX_ATTEMPTS_PER_ITEM) return null
        return currentAttemptCount + 1
    }
}
