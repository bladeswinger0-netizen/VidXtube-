package app.vidxtube.core.network

/**
 * Resolves lyric rows and word cues against the live Media3 playhead.
 *
 * Plain lyrics and section labels have no timestamp and are never assigned an
 * invented playback position. Offset is applied consistently at word level;
 * callers that already adjusted their playhead can continue using the default.
 */
object LyricsTimeline {
    fun activeWordIndex(line: LyricLine, positionMs: Long, offsetMs: Long = 0L): Int {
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
