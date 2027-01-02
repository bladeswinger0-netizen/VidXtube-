package app.vidxtube.swarlyx.service

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

internal object SwarlyxStreamRecovery {
    suspend fun <T : Any> refresh(
        statusCode: Int,
        refresh: suspend () -> T,
        apply: suspend (T) -> Unit
    ): Boolean {
        if (statusCode !in setOf(403, 410)) return false
        repeat(SwarlyxStreamRecoveryPolicy.MAX_REFRESHES) { attempt ->
            delay(SwarlyxStreamRecoveryPolicy.backoffMs(attempt))
            val fresh = try {
                refresh()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            } ?: return@repeat
            try {
                apply(fresh)
                return true
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // A failed application is not success; try the next bounded refresh.
            }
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
