package app.vidxtube.core.sabr.session

import app.vidxtube.core.sabr.protocol.SabrContextSendingPolicyMetadata
import app.vidxtube.core.sabr.protocol.SabrContextUpdate

/**
 * Bounded, in-memory implementation of the verified SABR context retention/send rules.
 *
 * Context values remain opaque bytes. This class never interprets, logs, persists,
 * or exports them outside the request snapshot returned to its caller.
 */
class SabrSessionContextStore(
    private val maxContextTypes: Int = DEFAULT_MAX_CONTEXT_TYPES,
    private val maxValueBytes: Int = DEFAULT_MAX_VALUE_BYTES,
    private val maxTotalValueBytes: Int = DEFAULT_MAX_TOTAL_VALUE_BYTES
) {
    data class ContextValue(val type: Int, val value: ByteArray)
    data class RequestSnapshot(
        val contextsToSend: List<ContextValue>,
        val unsentContextTypes: List<Int>
    )

    private val contexts = LinkedHashMap<Int, ByteArray>()
    private val activeTypes = LinkedHashSet<Int>()
    private var totalValueBytes = 0

    init {
        require(maxContextTypes in 1..DEFAULT_MAX_CONTEXT_TYPES)
        require(maxValueBytes in 1..DEFAULT_MAX_VALUE_BYTES)
        require(maxTotalValueBytes in 1..DEFAULT_MAX_TOTAL_VALUE_BYTES)
    }

    /**
     * Returns false for an incomplete update or an empty context value, matching
     * the upstream receiver's behavior. Invalid enum values and resource excess
     * are rejected rather than silently interpreted.
     */
    @Synchronized
    fun accept(update: SabrContextUpdate): Boolean {
        val type = update.type ?: return false
        val value = update.value ?: return false
        if (value.isEmpty()) return false
        require(type >= 0) { "SABR context type must be non-negative" }
        update.scope?.let { require(it in SCOPE_UNKNOWN..SCOPE_CONTENT_ADS) { "Unknown SABR context scope" } }
        val policy = update.writePolicy ?: WRITE_POLICY_UNSPECIFIED
        require(policy in WRITE_POLICY_UNSPECIFIED..WRITE_POLICY_KEEP_EXISTING) {
            "Unknown SABR context write policy"
        }
        require(value.size <= maxValueBytes) { "SABR context value exceeds per-value limit" }

        val existing = contexts[type]
        if (policy == WRITE_POLICY_KEEP_EXISTING && existing != null) return false

        val nextCount = if (existing == null) contexts.size + 1 else contexts.size
        require(nextCount <= maxContextTypes) { "Too many active SABR context types" }
        val nextTotal = totalValueBytes - (existing?.size ?: 0) + value.size
        require(nextTotal <= maxTotalValueBytes) { "SABR context values exceed aggregate limit" }

        contexts[type] = value.copyOf()
        totalValueBytes = nextTotal
        if (update.sendByDefault == true) activeTypes += type
        return true
    }

    /** Applies start, then stop, then discard lists in the order used upstream. */
    @Synchronized
    fun apply(policy: SabrContextSendingPolicyMetadata) {
        validateTypes(policy.startPolicy)
        validateTypes(policy.stopPolicy)
        validateTypes(policy.discardPolicy)
        policy.startPolicy.forEach { activeTypes += it }
        policy.stopPolicy.forEach { activeTypes -= it }
        policy.discardPolicy.forEach { type ->
            contexts.remove(type)?.let { totalValueBytes -= it.size }
        }
    }

    /** Defensive copies: a caller cannot mutate retained session context. */
    @Synchronized
    fun snapshotForRequest(): RequestSnapshot {
        val send = ArrayList<ContextValue>()
        val unsent = ArrayList<Int>()
        contexts.forEach { (type, value) ->
            if (type in activeTypes) send += ContextValue(type, value.copyOf())
            else unsent += type
        }
        return RequestSnapshot(send, unsent)
    }

    @Synchronized
    fun clear() {
        contexts.clear()
        activeTypes.clear()
        totalValueBytes = 0
    }

    @Synchronized fun contextTypeCount(): Int = contexts.size
    @Synchronized fun totalValueByteCount(): Int = totalValueBytes

    private fun validateTypes(types: List<Int>) {
        require(types.size <= MAX_POLICY_ENTRIES) { "SABR context policy list exceeds limit" }
        require(types.all { it >= 0 }) { "SABR context type must be non-negative" }
    }

    companion object {
        const val DEFAULT_MAX_CONTEXT_TYPES = 128
        const val DEFAULT_MAX_VALUE_BYTES = 256 * 1024
        const val DEFAULT_MAX_TOTAL_VALUE_BYTES = 1024 * 1024
        const val MAX_POLICY_ENTRIES = 1024

        const val SCOPE_UNKNOWN = 0
        const val SCOPE_PLAYBACK = 1
        const val SCOPE_REQUEST = 2
        const val SCOPE_WATCH_ENDPOINT = 3
        const val SCOPE_CONTENT_ADS = 4

        const val WRITE_POLICY_UNSPECIFIED = 0
        const val WRITE_POLICY_OVERWRITE = 1
        const val WRITE_POLICY_KEEP_EXISTING = 2
    }
}
