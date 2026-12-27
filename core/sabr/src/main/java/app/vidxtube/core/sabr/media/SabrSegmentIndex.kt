package app.vidxtube.core.sabr.media

import app.vidxtube.core.sabr.protocol.MediaHeaderMetadata
import app.vidxtube.core.sabr.protocol.SabrFormatId

/** Segment timing learned from an actual MEDIA_HEADER, never synthesized from bitrate guesses. */
data class SabrSegmentPoint(
    val formatId: SabrFormatId?, val segmentNumber: Int?, val startMs: Long,
    val durationMs: Long, val byteRangeStart: Long?, val isInitialization: Boolean
) { val endMs: Long get() = startMs + durationMs }

data class SabrSeekPoint(val segment: SabrSegmentPoint, val offsetWithinSegmentMs: Long)

/** Seek index with bounded sliding retention for long-running playback sessions. */
class SabrSegmentIndex(private val maxEntries: Int = DEFAULT_MAX_ENTRIES) {
    private val points = LinkedHashMap<String, SabrSegmentPoint>()
    init { require(maxEntries in 1..DEFAULT_MAX_ENTRIES) }

    @Synchronized fun record(header: MediaHeaderMetadata): Boolean {
        val start = header.startMs?.takeIf { it >= 0 } ?: return false
        val duration = header.durationMs?.takeIf { it > 0 } ?: return false
        require(start <= Long.MAX_VALUE - duration) { "SABR segment time range overflows" }
        val point = SabrSegmentPoint(header.formatId, header.segmentNum, start, duration,
            header.segmentByteRangeStart?.takeIf { it >= 0 }, header.isInitializationSegment == true)
        val key = listOf(header.formatId?.let(::formatKey) ?: "unknown", header.segmentNum ?: -1, start).joinToString(":")
        if (key in points) return false
        if (points.size >= maxEntries) {
            val oldest = points.entries.iterator()
            if (oldest.hasNext()) { oldest.next(); oldest.remove() }
        }
        points[key] = point
        return true
    }

    /** Resolves only observed timing; returns null if no known segment covers the requested position. */
    @Synchronized fun resolveSeek(positionMs: Long, formatId: SabrFormatId? = null): SabrSeekPoint? {
        require(positionMs >= 0) { "Seek position must not be negative" }
        val match = points.values.asSequence()
            .filter { !it.isInitialization && (formatId == null || it.formatId == formatId) }
            .sortedWith(compareBy<SabrSegmentPoint> { it.startMs }.thenBy { it.segmentNumber ?: Int.MAX_VALUE })
            .firstOrNull { positionMs >= it.startMs && positionMs < it.endMs } ?: return null
        return SabrSeekPoint(match, positionMs - match.startMs)
    }

    @Synchronized fun snapshot(): List<SabrSegmentPoint> =
        points.values.sortedWith(compareBy<SabrSegmentPoint> { it.startMs }.thenBy { it.segmentNumber ?: Int.MAX_VALUE })
    @Synchronized fun clear() = points.clear()
    @Synchronized fun size(): Int = points.size
    private fun formatKey(id: SabrFormatId) = "${id.itag ?: ""}:${id.lastModified ?: ""}:${id.xtags ?: ""}"
    companion object { const val DEFAULT_MAX_ENTRIES = 2048 }
}
