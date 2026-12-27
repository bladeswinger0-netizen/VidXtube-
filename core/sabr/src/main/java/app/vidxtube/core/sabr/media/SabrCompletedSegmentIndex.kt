package app.vidxtube.core.sabr.media

import app.vidxtube.core.sabr.protocol.SabrFormatId

/**
 * Timeline coverage derived only from fully assembled MEDIA segments.
 * Readahead is contiguous coverage from the requested playhead; gaps are never
 * bridged and initialization segments are excluded.
 *
 * Capacity is a sliding window: the oldest received interval is evicted rather
 * than allowing a long playback session to fail when the index reaches its cap.
 */
class SabrCompletedSegmentIndex(
    private val maxEntries: Int = DEFAULT_MAX_ENTRIES
) {
    private data class Interval(val startMs: Long, val endMs: Long)
    private data class Entry(val itag: Int, val interval: Interval)
    private val intervals = LinkedHashMap<Int, MutableList<Interval>>()
    private val insertionOrder = LinkedHashMap<String, Entry>()
    private var sequence = 0L

    init { require(maxEntries in 1..DEFAULT_MAX_ENTRIES) }

    @Synchronized
    fun record(segment: CompletedSabrSegment): Boolean {
        val header = segment.header
        val itag = header.formatId?.itag ?: return false
        if (header.isInitializationSegment == true) return false
        val start = header.startMs?.takeIf { it >= 0L } ?: return false
        val duration = header.durationMs?.takeIf { it > 0L } ?: return false
        require(start <= Long.MAX_VALUE - duration) { "Completed segment timeline overflows" }
        val end = start + duration
        if (intervals[itag]?.any { it.startMs == start && it.endMs == end } == true) return false

        if (insertionOrder.size >= maxEntries) evictOldest()
        check(sequence < Long.MAX_VALUE) { "Completed segment index sequence exhausted" }
        val interval = Interval(start, end)
        val list = intervals.getOrPut(itag) { mutableListOf() }
        list += interval
        list.sortBy { it.startMs }
        insertionOrder["${itag}:${start}:${end}:${sequence++}"] = Entry(itag, interval)
        return true
    }

    /** Returns null unless a completed segment covers the exact playhead. */
    @Synchronized
    fun readaheadMs(itag: Int, positionMs: Long): Long? {
        require(positionMs >= 0L) { "Playback position must not be negative" }
        val list = intervals[itag] ?: return null
        var cursor = positionMs
        var found = false
        for (interval in list) {
            if (interval.endMs <= cursor) continue
            if (interval.startMs > cursor) break
            found = true
            cursor = maxOf(cursor, interval.endMs)
        }
        return if (found) cursor - positionMs else null
    }

    @Synchronized fun size(): Int = insertionOrder.size
    @Synchronized fun clear() { intervals.clear(); insertionOrder.clear(); sequence = 0L }

    private fun evictOldest() {
        val oldest = insertionOrder.entries.iterator()
        if (!oldest.hasNext()) return
        val entry = oldest.next()
        val value = entry.value
        oldest.remove()
        intervals[value.itag]?.let { list ->
            list.remove(value.interval)
            if (list.isEmpty()) intervals.remove(value.itag)
        }
    }

    companion object { const val DEFAULT_MAX_ENTRIES = 4096 }
}
