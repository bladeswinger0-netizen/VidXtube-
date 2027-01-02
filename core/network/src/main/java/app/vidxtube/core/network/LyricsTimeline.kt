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

    /** Original-string character bounds for one provider-timed word. End is exclusive. */
    data class WordTextRange(val startIndex: Int, val endIndex: Int)

    /**
     * Maps every timed word onto the original lyric text without rebuilding or
     * normalizing that text. Whitespace differences and case differences are
     * tolerated; skipped punctuation is retained in the returned gaps. Missing,
     * reordered, or mismatched lexical tokens disable karaoke for the whole line.
     */
    fun alignWordsToText(line: LyricLine): List<WordTextRange>? {
        if (!hasValidWordTimeline(line)) return null
        val source = line.text
        var sourceCursor = 0
        val ranges = ArrayList<WordTextRange>(line.words.size)

        for (word in line.words) {
            val token = word.text
            var tokenCursor = 0
            while (tokenCursor < token.length && token[tokenCursor].isWhitespace()) tokenCursor++
            if (tokenCursor == token.length) return null

            // Punctuation between provider tokens may be absent from cue text,
            // but skipping an actual letter/digit would conceal a missing word.
            while (sourceCursor < source.length &&
                source[sourceCursor].isWhitespace().not() &&
                !source[sourceCursor].isLetterOrDigit() &&
                !source[sourceCursor].equals(token[tokenCursor], ignoreCase = true)
            ) {
                sourceCursor++
            }
            while (sourceCursor < source.length && source[sourceCursor].isWhitespace()) sourceCursor++
            if (sourceCursor >= source.length ||
                !source[sourceCursor].equals(token[tokenCursor], ignoreCase = true)
            ) return null

            val start = sourceCursor
            var end = sourceCursor
            while (tokenCursor < token.length) {
                while (tokenCursor < token.length && token[tokenCursor].isWhitespace()) tokenCursor++
                if (tokenCursor >= token.length) break
                while (sourceCursor < source.length && source[sourceCursor].isWhitespace()) sourceCursor++
                if (sourceCursor >= source.length ||
                    !source[sourceCursor].equals(token[tokenCursor], ignoreCase = true)
                ) return null
                end = sourceCursor + 1
                sourceCursor++
                tokenCursor++
            }
            ranges += WordTextRange(start, end)
        }
        return ranges
    }

    private fun adjustedPlayhead(positionMs: Long, offsetMs: Long): Long {
        val adjusted = when {
            offsetMs > 0L && positionMs < Long.MIN_VALUE + offsetMs -> Long.MIN_VALUE
            offsetMs < 0L && positionMs > Long.MAX_VALUE + offsetMs -> Long.MAX_VALUE
            else -> positionMs - offsetMs
        }
        return adjusted.coerceAtLeast(0L)
    }

    fun activeWordIndex(line: LyricLine, positionMs: Long, offsetMs: Long = 0L): Int {
        if (!hasValidWordTimeline(line)) return -1
        val playhead = adjustedPlayhead(positionMs, offsetMs)
        return line.words.indexOfLast { it.startTimeMs <= playhead && playhead < it.endTimeMs }
    }

    fun activeLineIndex(lines: List<LyricLine>, positionMs: Long, offsetMs: Long = 0L): Int {
        val playhead = adjustedPlayhead(positionMs, offsetMs)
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
