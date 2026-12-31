package app.vidxtube.core.player

import app.vidxtube.core.model.SabrPlaybackMetadata
import java.util.UUID

/** Bounded same-process handoff; proof tokens never enter Intents or persistent storage. */
internal object SabrPlaybackRegistry {
    private data class Entry(val createdAtMs: Long, val metadata: SabrPlaybackMetadata)
    private val vidxlyEntries = LinkedHashMap<String, Entry>()
    private val swarlyxEntries = LinkedHashMap<String, Entry>()
    private const val TTL_MS = 120_000L
    private const val MAX_ENTRIES = 8

    @Synchronized fun register(metadata: SabrPlaybackMetadata): String = registerInto(vidxlyEntries, metadata)
    @Synchronized fun registerSwarlyx(metadata: SabrPlaybackMetadata): String = registerInto(swarlyxEntries, metadata)
    @Synchronized fun take(id: String?): SabrPlaybackMetadata? = takeFrom(vidxlyEntries, id)
    @Synchronized fun takeSwarlyx(id: String?): SabrPlaybackMetadata? = takeFrom(swarlyxEntries, id)
    @Synchronized fun discard(id: String?) = discardFrom(vidxlyEntries, id)
    @Synchronized fun discardSwarlyx(id: String?) = discardFrom(swarlyxEntries, id)
    @Synchronized fun clearAll() = clear(vidxlyEntries)
    @Synchronized fun clearSwarlyx() = clear(swarlyxEntries)

    private fun registerInto(entries: LinkedHashMap<String, Entry>, metadata: SabrPlaybackMetadata): String {
        purgeExpired(entries)
        if (entries.size >= MAX_ENTRIES) {
            metadata.clearProofToken()
            throw IllegalStateException("Too many pending SABR playback handoffs")
        }
        val id = UUID.randomUUID().toString()
        entries[id] = Entry(System.currentTimeMillis(), metadata)
        return id
    }

    private fun takeFrom(entries: LinkedHashMap<String, Entry>, id: String?): SabrPlaybackMetadata? {
        if (id.isNullOrBlank()) return null
        purgeExpired(entries)
        return entries.remove(id)?.metadata
    }

    private fun discardFrom(entries: LinkedHashMap<String, Entry>, id: String?) {
        if (!id.isNullOrBlank()) entries.remove(id)?.metadata?.clearProofToken()
    }

    private fun clear(entries: LinkedHashMap<String, Entry>) {
        entries.values.forEach { it.metadata.clearProofToken() }
        entries.clear()
    }

    private fun purgeExpired(entries: LinkedHashMap<String, Entry>) {
        val cutoff = System.currentTimeMillis() - TTL_MS
        val iterator = entries.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            if (entry.value.createdAtMs < cutoff) {
                entry.value.metadata.clearProofToken()
                iterator.remove()
            }
        }
    }
}
