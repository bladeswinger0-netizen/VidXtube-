package app.vidxtube.swarlyx.service

import kotlinx.coroutines.delay

internal object SwarlyxStreamRecovery {
    suspend fun <T : Any> refresh(statusCode: Int, refresh: suspend () -> T, apply: suspend (T) -> Unit): Boolean {
        if (statusCode !in setOf(403, 410)) return false
        repeat(SwarlyxStreamRecoveryPolicy.MAX_REFRESHES) { attempt ->
            delay(SwarlyxStreamRecoveryPolicy.backoffMs(attempt))
            val fresh = runCatching { refresh() }.getOrNull() ?: return@repeat
            apply(fresh)
            return true
        }
        return false
    }
    fun responseCode(cause: Throwable?): Int? {
        var current = cause
        val visited = HashSet<Throwable>()
        while (current != null && visited.add(current)) {
            val candidate = current
            if (candidate.javaClass.name.endsWith("InvalidResponseCodeException")) {
                val field = runCatching {
                    candidate.javaClass.getDeclaredField("responseCode").apply { isAccessible = true }
                }.getOrNull()
                field?.let { runCatching { it.getInt(candidate) }.getOrNull() }?.let { return it }
            }
            current = candidate.cause
        }
        return null
    }
}
