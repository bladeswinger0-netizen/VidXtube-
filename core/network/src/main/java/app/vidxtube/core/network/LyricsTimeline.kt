package app.vidxtube.core.network

/**
 * Resolves the lyric row aligned with the live Media3 playhead.
 *
 * Plain lyrics and section labels have no timestamp and are never assigned an
 * invented playback position. The lookup also tolerates provider rows arriving
 * out of order, so a malformed response cannot move highlighting backwards.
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
