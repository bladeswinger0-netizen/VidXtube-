package app.vidxtube.swarlyx.lyrics

import android.content.Context
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * On-device syncedlyrics adapter. Python/provider failures are deliberately non-fatal:
 * SwarlyxViewModel continues to its native LRCLIB and InnerTube fallbacks.
 */
class ChaquopyLyricsClient(context: Context) {
    private val appContext = context.applicationContext
    private val cache = LinkedHashMap<String, SwarlyxTrackLyrics>(24, 0.75f, true)

    suspend fun getLyrics(
        titleRaw: String,
        artistRaw: String,
        durationSeconds: Long?
    ): SwarlyxTrackLyrics? = withContext(Dispatchers.IO) {
        val title = titleRaw.trim()
        val artist = artistRaw.replace(Regex("""\s*-\s*Topic$""", RegexOption.IGNORE_CASE), "").trim()
        if (title.isBlank()) return@withContext null

        val key = "${title.lowercase()}|${artist.lowercase()}|${durationSeconds ?: 0L}"
        synchronized(cache) { cache[key]?.let { return@withContext it } }

        try {
            ensurePython()
            val payload = Python.getInstance()
                .getModule("swarlyx_lyrics")
                .callAttr("get_lyrics", title, artist)
                .toString()
            val response = JSONObject(payload)
            val rawLyrics = response.optString("lyrics")
                .takeIf { it.isNotBlank() && it != "null" } ?: return@withContext null
            val provider = response.optString("provider")
                .takeIf { it.isNotBlank() && it != "null" }
            val parsed = parse(rawLyrics, provider) ?: return@withContext null
            synchronized(cache) { cache[key] = parsed }
            parsed
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * Computes Indic-script romanization in Python on Dispatchers.IO. Results are
     * cached per exact line batch, so toggling ROMANIZE never runs transliteration
     * work during composition or scrolling.
     */
    suspend fun romanizeLines(lines: List<String>): List<String?> = withContext(Dispatchers.IO) {
        if (lines.isEmpty()) return@withContext emptyList()
        val key = lines.joinToString("\u001f")
        synchronized(romanizationCache) {
            romanizationCache[key]?.let { return@withContext it }
        }
        try {
            ensurePython()
            val encoded = org.json.JSONArray(lines).toString()
            val payload = Python.getInstance()
                .getModule("swarlyx_lyrics")
                .callAttr("romanize_lines", encoded)
                .toString()
            val array = JSONObject(payload).optJSONArray("lines") ?: return@withContext emptyList()
            val result = lines.indices.map { index ->
                if (index >= array.length() || array.isNull(index)) null
                else array.optString(index).takeIf(String::isNotBlank)
            }
            synchronized(romanizationCache) {
                romanizationCache[key] = result
                while (romanizationCache.size > 24) romanizationCache.remove(romanizationCache.keys.first())
            }
            result
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Throwable) {
            emptyList()
        }
    }

    private fun ensurePython() {
        synchronized(PYTHON_LOCK) {
            if (!Python.isStarted()) {
                Python.start(AndroidPlatform(appContext))
            }
        }
    }

    private fun parse(raw: String, provider: String?): SwarlyxTrackLyrics? {
        val linePattern = Regex("""^\[(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?](.*)$""")
        val wordPattern = Regex("""<((?:\d{1,2}):\d{2}(?:[.:]\d{1,3})?)>""")
        fun toMs(value: String): Long? {
            val parts = value.split(":")
            if (parts.size != 2) return null
            val seconds = parts[1].replace(',', '.')
            val whole = seconds.substringBefore('.').toLongOrNull() ?: return null
            val fraction = seconds.substringAfter('.', "").take(3).padEnd(3, '0').toLongOrNull() ?: 0L
            return (parts[0].toLongOrNull() ?: return null) * 60_000L + whole * 1_000L + fraction
        }

        val lines = raw.lineSequence().mapNotNull { sourceLine ->
            val match = linePattern.matchEntire(sourceLine.trim()) ?: return@mapNotNull null
            val lineStart = toMs("${match.groupValues[1]}:${match.groupValues[2]}.${match.groupValues[3].ifBlank { "0" }}") ?: return@mapNotNull null
            val body = match.groupValues[4]
            val markers = wordPattern.findAll(body).toList()
            val words = markers.mapIndexedNotNull { index, marker ->
                val start = toMs(marker.groupValues[1]) ?: return@mapIndexedNotNull null
                val end = markers.getOrNull(index + 1)?.let { toMs(it.groupValues[1]) } ?: (start + 450L)
                val endIndex = markers.getOrNull(index + 1)?.range?.first ?: body.length
                val text = body.substring(marker.range.last + 1, endIndex).trim()
                if (text.isBlank()) null else SwarlyxWordTiming(text, start, maxOf(start + 80L, end))
            }
            val plainLine = body.replace(wordPattern, "").trim()
            if (plainLine.isBlank() && words.isEmpty()) null
            else SwarlyxLyricLine(lineStart, plainLine.ifBlank { words.joinToString("") { it.text } }, words)
        }.toList().sortedBy(SwarlyxLyricLine::timestampMs)

        if (lines.isNotEmpty()) {
            return SwarlyxTrackLyrics(
                plainLyrics = lines.joinToString("\n") { it.text },
                syncedLines = lines,
                isSynced = true,
                source = provider?.let { "SyncedLyrics · $it" } ?: "SyncedLyrics",
                rawLyrics = raw
            )
        }

        val plain = raw.trim().takeIf { it.isNotBlank() && !it.startsWith("[") }
            ?: return null
        return SwarlyxTrackLyrics(
            plainLyrics = plain,
            syncedLines = emptyList(),
            isSynced = false,
            source = provider?.let { "SyncedLyrics · $it" } ?: "SyncedLyrics",
            rawLyrics = raw
        )
    }

    companion object {
        private val PYTHON_LOCK = Any()
    }

    private val romanizationCache = LinkedHashMap<String, List<String?>>(24, 0.75f, true)
}
