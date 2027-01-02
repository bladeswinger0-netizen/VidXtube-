package app.vidxtube.core.network

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.w3c.dom.Element
import org.w3c.dom.Node
import org.xml.sax.InputSource
import java.io.IOException
import java.io.StringReader
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Client for the documented public Better Lyrics API only.
 * The default endpoint is cache-first; documented QQ and KuGou endpoints
 * provide keyless fallbacks. No private extension endpoints or credentials.
 */
internal class BetterLyricsProvider(private val client: OkHttpClient) {
    fun findLyrics(title: String, artist: String, album: String?, durationMs: Long?, videoId: String?): LyricsDocument? {
        val durationSeconds = durationMs?.takeIf { it > 0L }?.let { (it + 500L) / 1_000L } ?: return null
        listOf("/getLyrics", "/qq/getLyrics", "/kugou/getLyrics").forEach { endpoint ->
            val response = request(endpoint, title, artist, album, durationSeconds, videoId) ?: return@forEach
            val parsed = parsePayload(response, endpoint, title, artist, durationMs, videoId)
            if (parsed != null) return parsed
        }
        return null
    }

    private fun request(endpoint: String, title: String, artist: String, album: String?, durationSeconds: Long, videoId: String?): String? {
        val url = ("https://api.betterlyrics.org" + endpoint).toHttpUrl().newBuilder()
            .addQueryParameter("s", title)
            .addQueryParameter("a", artist)
            .addQueryParameter("al", album.orEmpty())
            .addQueryParameter("d", durationSeconds.toString())
            .apply { if (endpoint == "/getLyrics" && !videoId.isNullOrBlank()) addQueryParameter("videoId", videoId) }
            .build()
        val request = Request.Builder().url(url)
            .header("User-Agent", "Swarlyx/1.2 (Android lyrics lookup; https://github.com/bladeswinger0-netizen/VidXtube-)")
            .get().build()
        return try {
            client.newCall(request).apply { timeout().timeout(5, TimeUnit.SECONDS) }.execute().use { response ->
                if (!response.isSuccessful) null else response.body?.string()?.takeIf(String::isNotBlank)
            }
        } catch (_: IOException) { null }
    }

    companion object {
        const val PROVIDER_NAME = "Better Lyrics"
        const val CACHE_PREFIX = "BETTER_LYRICS_V1:"
        private const val MIN_MATCH_SCORE = 0.80
        private val json = Json { ignoreUnknownKeys = true }
        private val qrcLine = Regex("""^\[(\d+),(\d+)](.*)$""")
        private val qrcWord = Regex("""\((\d+),(\d+)\)""")
        private val creditLine = Regex(
            """^(lyrics by|composed by|written by|arranged by|producer|作词|作曲|编曲|制作人)\s*[:：]""",
            RegexOption.IGNORE_CASE
        )

        internal fun parsePayload(body: String, endpoint: String, requestedTitle: String, requestedArtist: String,
            requestedDurationMs: Long?, videoId: String?): LyricsDocument? {
            val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return null
            val payload = root["ttml"]?.jsonPrimitive?.contentOrNull
                ?: root["lyrics"]?.jsonPrimitive?.contentOrNull ?: return null
            val score = root["score"]?.jsonPrimitive?.doubleOrNull
            if (score != null && (!score.isFinite() || score < MIN_MATCH_SCORE)) return null
            val lines = when (endpoint) {
                "/getLyrics", "/ttml/getLyrics" -> parseTtml(payload)
                "/qq/getLyrics" -> parseQrc(payload, requestedTitle, requestedArtist, requestedDurationMs)
                "/kugou/getLyrics" -> LyricsRepository.parseLrcLines(payload)
                else -> return null
            }
            val durationLimit = requestedDurationMs?.let { duration ->
                if (duration > Long.MAX_VALUE - 15_000L) Long.MAX_VALUE else duration + 15_000L
            }
            fun beyondDurationTolerance(timestamp: Long): Boolean =
                requestedDurationMs != null && timestamp > requestedDurationMs &&
                    timestamp - requestedDurationMs > 15_000L
            val usable = lines.mapNotNull { line ->
                val lineTime = line.timestampMs
                if (line.text.isBlank() || (lineTime != null &&
                    (lineTime < 0L || beyondDurationTolerance(lineTime)))) {
                    return@mapNotNull null
                }
                // Keep only real, ordered provider cues. Reject overlaps and
                // timestamps beyond the recording instead of letting malformed
                // metadata drive a misleading karaoke highlight.
                var previousEnd = -1L
                val validWords = line.words.sortedBy { it.startTimeMs }.mapNotNull { word ->
                    val start = word.startTimeMs
                    val rawEnd = word.endTimeMs
                    if (start < 0L || rawEnd <= start || start < previousEnd ||
                        beyondDurationTolerance(start)
                    ) return@mapNotNull null
                    val end = durationLimit?.let { rawEnd.coerceAtMost(it) } ?: rawEnd
                    if (end <= start) return@mapNotNull null
                    previousEnd = end
                    word.copy(endTimeMs = end)
                }
                line.copy(words = validWords)
            }
            if (usable.isEmpty()) return null
            if (score == null && requestedDurationMs == null) return null
            val normalized = usable.sortedBy { it.timestampMs ?: Long.MAX_VALUE }
            val provider = when (endpoint) {
                "/qq/getLyrics" -> "Better Lyrics · QQ"
                "/kugou/getLyrics" -> "Better Lyrics · KuGou"
                else -> "Better Lyrics · TTML"
            }
            return LyricsDocument(requestedTitle, requestedArtist, normalized,
                normalized.any { it.timestampMs != null || it.words.isNotEmpty() },
                provider, CACHE_PREFIX + endpoint + "\n" + body)
        }

        private fun parseTtml(source: String): List<LyricLine> {
            val document = parseXml(source) ?: return emptyList()
            return descendants(document.documentElement, "p").mapNotNull { paragraph ->
                // Better Lyrics TTML can wrap timed syllables in untimed formatting spans,
                // or nest timed spans. Collect only the outermost timed text unit so nested
                // formatting never duplicates the lyric text or creates overlapping words.
                val words = mutableListOf<LyricWord>()
                fun hasTimedDescendant(element: Element): Boolean {
                    var child = element.firstChild
                    while (child != null) {
                        if (child.nodeType == Node.ELEMENT_NODE) {
                            val nested = child as Element
                            val name = nested.localName ?: nested.tagName.substringAfter(':')
                            if (name == "span" &&
                                (parseTime(nested.getAttribute("begin")) != null || hasTimedDescendant(nested))) {
                                return true
                            }
                            if (hasTimedDescendant(nested)) return true
                        }
                        child = child.nextSibling
                    }
                    return false
                }
                fun collectTimedSpans(parent: Element, separator: StringBuilder = StringBuilder()) {
                    var child = parent.firstChild
                    while (child != null) {
                        if (child.nodeType == Node.TEXT_NODE || child.nodeType == Node.CDATA_SECTION_NODE) {
                            val between = child.nodeValue.orEmpty()
                            if (between.isNotBlank()) separator.append(between)
                            else if (between.isNotEmpty() && words.isNotEmpty()) separator.append(' ')
                        } else if (child.nodeType == Node.ELEMENT_NODE) {
                            val element = child as Element
                            val name = element.localName ?: element.tagName.substringAfter(':')
                            if (name == "span") {
                                val start = parseTime(element.getAttribute("begin"))
                                if (start != null && !hasTimedDescendant(element)) {
                                    val text = separator.toString() + element.textContent.orEmpty()
                                    separator.clear()
                                    if (text.isNotEmpty()) {
                                        val end = parseTime(element.getAttribute("end"))?.takeIf { it > start } ?: start
                                        words += LyricWord(start, end, text)
                                    }
                                } else {
                                    collectTimedSpans(element, separator)
                                }
                            } else {
                                collectTimedSpans(element, separator)
                            }
                        }
                        child = child.nextSibling
                    }
                }
                collectTimedSpans(paragraph)
                words.sortBy { it.startTimeMs }
                val text = if (words.isNotEmpty()) words.joinToString("") { it.text }
                    else paragraph.textContent.orEmpty()
                if (text.isBlank()) return@mapNotNull null
                val lineStart = parseTime(paragraph.getAttribute("begin")) ?: words.firstOrNull()?.startTimeMs
                val lineEnd = parseTime(paragraph.getAttribute("end"))
                val completedWords = words.mapIndexed { index, word ->
                    if (word.endTimeMs > word.startTimeMs) word else {
                        val nextStart = words.drop(index + 1).firstOrNull { it.startTimeMs > word.startTimeMs }?.startTimeMs
                        val end = nextStart ?: lineEnd ?: (word.startTimeMs + 500L)
                        word.copy(endTimeMs = end.coerceAtLeast(word.startTimeMs + 1L))
                    }
                }
                LyricLine(lineStart, text.trim(), completedWords)
            }
        }

        private fun parseQrc(source: String, title: String, artist: String, durationMs: Long?): List<LyricLine> {
            val xml = parseXml(source)
            val body = xml?.let {
                val nodes = it.getElementsByTagName("Lyric_1")
                if (nodes.length > 0) (nodes.item(0) as? Element)?.getAttribute("LyricContent")?.takeIf(String::isNotBlank)
                else null
            } ?: source.takeIf { it.contains(Regex("""^\[\d+,\d+]""")) } ?: return emptyList()
            val titleKey = normalize(title)
            val artistKey = normalize(artist)
            data class Pending(val start: Long, val duration: Long, val text: String, val words: List<LyricWord>)
            val pending = body.lineSequence().mapNotNull { raw ->
                val header = qrcLine.matchEntire(raw.trim()) ?: return@mapNotNull null
                val start = header.groupValues[1].toLongOrNull() ?: return@mapNotNull null
                val lineDuration = header.groupValues[2].toLongOrNull() ?: 0L
                val rest = header.groupValues[3]
                val tokens = qrcWord.findAll(rest).toList()
                val words = tokens.mapIndexedNotNull { index, token ->
                    val wordStart = token.groupValues[1].toLongOrNull() ?: return@mapIndexedNotNull null
                    val length = token.groupValues[2].toLongOrNull() ?: 0L
                    val previousEnd = if (index == 0) 0 else tokens[index - 1].range.last + 1
                    val wordText = rest.substring(previousEnd, token.range.first)
                    if (wordText.isBlank()) null else LyricWord(wordStart,
                        if (length > 0L && wordStart <= Long.MAX_VALUE - length) wordStart + length else wordStart, wordText)
                }
                val lineText = if (words.isNotEmpty()) words.joinToString("") { it.text }.trim() else rest.trim()
                val key = normalize(lineText)
                if (lineText.isBlank() || creditLine.containsMatchIn(lineText) || key == titleKey || key == artistKey)
                    return@mapNotNull null
                Pending(start, lineDuration, lineText, words)
            }.sortedBy { it.start }.toList()
            return pending.mapIndexed { index, line ->
                val nextLine = pending.getOrNull(index + 1)?.start
                val lineEnd = if (line.duration > 0L && line.start <= Long.MAX_VALUE - line.duration)
                    line.start + line.duration else nextLine ?: durationMs ?: line.start + 500L
                val words = line.words.mapNotNull { word ->
                    // QRC word offsets are absolute recording offsets. Keep a cue
                    // only when it is inside this line's own declared time window.
                    // Never stretch a zero-length or out-of-line cue into karaoke.
                    val start = word.startTimeMs
                    val end = word.endTimeMs
                    if (start < line.start || start >= lineEnd || end <= start) return@mapNotNull null
                    val clippedEnd = end.coerceAtMost(lineEnd)
                    if (clippedEnd <= start) null else word.copy(endTimeMs = clippedEnd)
                }
                LyricLine(line.start, line.text, words)
            }
        }

        private fun parseXml(source: String): org.w3c.dom.Document? = runCatching {
            val factory = DocumentBuilderFactory.newInstance().apply {
                isNamespaceAware = true
                isXIncludeAware = false
                setExpandEntityReferences(false)
                setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
                setFeature("http://xml.org/sax/features/external-general-entities", false)
                setFeature("http://xml.org/sax/features/external-parameter-entities", false)
            }
            factory.newDocumentBuilder().parse(InputSource(StringReader(source)))
        }.getOrNull()

        private fun descendants(root: Element, localName: String): List<Element> {
            val result = mutableListOf<Element>()
            fun visit(node: Node) {
                var child = node.firstChild
                while (child != null) {
                    if (child.nodeType == Node.ELEMENT_NODE) {
                        val element = child as Element
                        val name = element.localName ?: element.tagName.substringAfter(':')
                        if (name == localName) result += element
                        visit(element)
                    }
                    child = child.nextSibling
                }
            }
            visit(root)
            return result
        }

        private fun parseTime(raw: String?): Long? {
            val value = raw?.trim()?.takeIf(String::isNotEmpty) ?: return null
            if (value.endsWith("ms")) return value.dropLast(2).toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 }?.toLong()
            if (value.endsWith("s")) return value.dropLast(1).toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 }?.let { (it * 1_000.0).toLong() }
            if (value.endsWith("m")) return value.dropLast(1).toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 }?.let { (it * 60_000.0).toLong() }
            val parts = value.split(':')
            if (parts.size !in 2..3) return null
            val seconds = parts.last().toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 } ?: return null
            val minutes = parts[parts.size - 2].toLongOrNull()?.takeIf { it >= 0L } ?: return null
            val hours = if (parts.size == 3) parts[0].toLongOrNull()?.takeIf { it >= 0L } ?: return null else 0L
            val total = hours * 3_600_000.0 + minutes * 60_000.0 + seconds * 1_000.0
            return total.takeIf { it.isFinite() && it <= Long.MAX_VALUE.toDouble() }?.toLong()
        }

        private fun normalize(value: String): String =
            value.lowercase(Locale.ROOT).replace(Regex("""[^\p{L}\p{N}]+"""), " ").trim()
                .replace(Regex("""\s+"""), " ")
    }
}
