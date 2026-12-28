package app.vidxtube.core.player

import app.vidxtube.core.model.SabrPlaybackMetadata
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/** Same-process, short-lived handoff. Secrets are never serialized into Intents or preferences. */
internal object SabrPlaybackRegistry {
    private data class Entry(val createdAtMs: Long, val metadata: SabrPlaybackMetadata)
    private val entries = ConcurrentHashMap<String, Entry>()
    private const val TTL_MS = 120_000L
    private const val MAX_ENTRIES = 8

    fun register(metadata: SabrPlaybackMetadata): String {
        purge()
        check(entries.size < MAX_ENTRIES) { "Too many pending SABR playback handoffs" }
        val id = UUID.randomUUID().toString()
        entries[id] = Entry(System.currentTimeMillis(), metadata)
        return id
    }

    fun take(id: String?): SabrPlaybackMetadata? {
        if (id.isNullOrBlank()) return null
        purge()
        return entries.remove(id)?.metadata
    }

    fun discard(id: String?) {
        if (!id.isNullOrBlank()) entries.remove(id)
    }

    private fun purge() {
        val cutoff = System.currentTimeMillis() - TTL_MS
        entries.entries.removeIf { it.value.createdAtMs < cutoff }
    }
}
