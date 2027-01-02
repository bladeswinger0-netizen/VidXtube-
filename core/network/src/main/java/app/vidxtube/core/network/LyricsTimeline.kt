package app.vidxtube.core.network

/**
 * Resolves lyric rows and word cues against the live Media3 playhead.
 *
 * Plain lyrics and section labels have no timestamp and are never assigned an
 * invented playback position. Offset is applied consistently at word level;
 * callers that already adjusted their playhead can continue using the default.
 */
object LyricsTimeline {
    /** True only when the complete provider timeline is safe to render as karaoke. */
    fun hasValidWordTimeline(line: LyricLine): Boolean {
        val words = line.words
        if (words.isEmpty() || words.any {
                it.startTimeMs < 0L || it.endTimeMs <= it.startTimeMs || it.text.isBlank()
            }
        ) return false
        return words.zipWithNext().all { (current, next) ->
            current.startTimeMs < next.startTimeMs && current.endTimeMs <= next.startTimeMs
        }
    }

    fun activeWordIndex(line: LyricLine, positionMs: Long, offsetMs: Long = 0L): Int {
        if (!hasValidWordTimeline(line)) return -1
        val playhead = (positionMs - offsetMs).coerceAtLeast(0L)
        return line.words.indexOfLast { it.startTimeMs <= playhead && playhead < it.endTimeMs }
    }

    fun activeLineIndex(lines: List<LyricLine>, positionMs: Long, offsetMs: Long = 0L): Int {
        val playhead = (positionMs - offsetMs).coerceAtLeast(0L)
        var activeIndex = -1
        var activeTimestamp = Long.MIN_VALUE
        lines.forEachIndexed { index, line ->
            val timestamp = line.timestampMs ?: return@forEachIndexed
            if (timestamp >= 0L && timestamp <= playhead && timestamp >= activeTimestamp) {
                activeIndex = index
                activeTimestamp = timestamp
            }
        }
        return activeIndex
    }
}
