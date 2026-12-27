package app.vidxtube.core.sabr.session

import app.vidxtube.core.model.SabrPlaybackByteRange
import app.vidxtube.core.model.SabrPlaybackFormat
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

    /**
     * Enriches the manifest inventory with the matching UMP initialization
     * metadata. Identity is the complete (itag, lastModified, xtags) tuple;
     * opaque FormatStream bytes are deliberately not converted into media bytes.
     */
    @Synchronized fun mergeInto(manifestFormats: List<SabrPlaybackFormat>): List<SabrPlaybackFormat> {
        val merged = manifestFormats.map { base ->
            val metadata = entries[Key(base.itag, base.lastModified, base.xtags)]
            if (metadata == null) base else base.withInitialization(metadata)
        }.toMutableList()
        val known = manifestFormats.mapTo(HashSet()) { Key(it.itag, it.lastModified, it.xtags) }
        entries.forEach { (key, metadata) ->
            if (key !in known) {
                metadata.toPlaybackFormatOrNull()?.let(merged::add)
            }
        }
        return merged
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

    private fun FormatInitializationMetadata.toPlaybackFormatOrNull(): SabrPlaybackFormat? {
        val id = formatId ?: return null
        val itag = id.itag?.takeIf { it > 0 } ?: return null
        return SabrPlaybackFormat(
            itag = itag,
            mimeType = mimeType?.takeIf(String::isNotBlank),
            codecs = null,
            width = null,
            height = null,
            bitrate = null,
            audioTrackId = null,
            language = null,
            isDrc = false,
            durationMs = endTimeMs?.takeIf { it >= 0L },
            lastModified = id.lastModified,
            xtags = id.xtags,
            initializationRange = initSegmentRange.toPlaybackRange(),
            indexRange = indexRange.toPlaybackRange(),
            endSegmentNum = endSegmentNum,
            endTimeTicks = endTimeTicks,
            endTimeTimescale = endTimeTimescale,
            clipId = clipId
        )
    }

    private fun SabrPlaybackFormat.withInitialization(metadata: FormatInitializationMetadata) = copy(
        mimeType = metadata.mimeType?.takeIf(String::isNotBlank) ?: mimeType,
        durationMs = metadata.endTimeMs?.takeIf { it >= 0L } ?: durationMs,
        initializationRange = metadata.initSegmentRange.toPlaybackRange() ?: initializationRange,
        indexRange = metadata.indexRange.toPlaybackRange() ?: indexRange,
        endSegmentNum = metadata.endSegmentNum ?: endSegmentNum,
        endTimeTicks = metadata.endTimeTicks ?: endTimeTicks,
        endTimeTimescale = metadata.endTimeTimescale ?: endTimeTimescale,
        clipId = metadata.clipId ?: clipId
    )

    private fun app.vidxtube.core.sabr.protocol.SabrByteRange?.toPlaybackRange(): SabrPlaybackByteRange? {
        this ?: return null
        val start = (start ?: legacyStart)?.toLong() ?: return null
        val end = (end ?: legacyEnd)?.toLong() ?: return null
        if (start < 0L || end < start) return null
        return SabrPlaybackByteRange(start, end)
    }

    companion object {
        const val DEFAULT_MAX_ENTRIES = 128
        const val DEFAULT_MAX_ENTRY_BYTES = 256 * 1024
        const val DEFAULT_MAX_TOTAL_BYTES = 1024 * 1024
    }
}
