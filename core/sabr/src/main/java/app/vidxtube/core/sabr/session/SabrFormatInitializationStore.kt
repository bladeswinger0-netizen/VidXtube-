package app.vidxtube.core.sabr.session

import app.vidxtube.core.sabr.protocol.FormatInitializationMetadata
import app.vidxtube.core.sabr.protocol.SabrFormatId

/** Bounded registry keyed by the complete verified FormatId tuple. */
class SabrFormatInitializationStore(
    private val maxEntries: Int = DEFAULT_MAX_ENTRIES,
    private val maxEntryBytes: Int = DEFAULT_MAX_ENTRY_BYTES,
    private val maxTotalBytes: Int = DEFAULT_MAX_TOTAL_BYTES
) {
    data class Snapshot(val entries: List<FormatInitializationMetadata>, val totalOpaqueBytes: Int)
    private data class Key(val itag: Int, val lastModified: Long?, val xtags: String?)
    private val entries = LinkedHashMap<Key, FormatInitializationMetadata>()
    private var totalBytes = 0

    init {
        require(maxEntries in 1..DEFAULT_MAX_ENTRIES)
        require(maxEntryBytes in 1..DEFAULT_MAX_ENTRY_BYTES)
        require(maxTotalBytes >= maxEntryBytes && maxTotalBytes <= DEFAULT_MAX_TOTAL_BYTES)
    }

    @Synchronized fun accept(metadata: FormatInitializationMetadata): Boolean {
        val key = metadata.formatId?.let(::key) ?: return false
        val stream = metadata.formatStream
        require(stream == null || stream.size <= maxEntryBytes) { "Format initialization stream exceeds entry limit" }
        val previous = entries[key]
        val oldSize = previous?.formatStream?.size ?: 0
        val newSize = stream?.size ?: 0
        require(newSize <= maxTotalBytes - (totalBytes - oldSize)) { "Format initialization registry exceeds aggregate limit" }
        if (previous == null) require(entries.size < maxEntries) { "Too many format initialization entries" }
        entries[key] = metadata.copy(formatStream = stream?.copyOf())
        totalBytes = totalBytes - oldSize + newSize
        return true
    }

    @Synchronized fun find(id: SabrFormatId?): FormatInitializationMetadata? {
        val found = id?.let(::key)?.let(entries::get) ?: return null
        return found.copy(formatStream = found.formatStream?.copyOf())
    }

    @Synchronized fun snapshot() = Snapshot(entries.values.map {
        it.copy(formatStream = it.formatStream?.copyOf())
    }, totalBytes)

    @Synchronized fun clear() { entries.clear(); totalBytes = 0 }
    @Synchronized fun size() = entries.size
    @Synchronized fun opaqueByteCount() = totalBytes

    private fun key(id: SabrFormatId): Key? {
        val itag = id.itag?.takeIf { it > 0 } ?: return null
        return Key(itag, id.lastModified, id.xtags)
    }

    companion object {
        const val DEFAULT_MAX_ENTRIES = 128
        const val DEFAULT_MAX_ENTRY_BYTES = 256 * 1024
        const val DEFAULT_MAX_TOTAL_BYTES = 1024 * 1024
    }
}
