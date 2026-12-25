package app.vidxtube

import android.icu.text.Transliterator
import java.util.concurrent.ConcurrentHashMap

/** Device-local ICU romanization; lyric text is never sent to a translation service. */
internal object SwarlyxRomanizer {
    private val cache = ConcurrentHashMap<String, String>()
    private val transliterator: Transliterator by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        Transliterator.getInstance("Any-Latin; Latin-ASCII")
    }

    fun romanize(text: String): String? {
        if (text.isBlank() || text.none { it.code > 0x7F }) return null
        return cache.getOrPut(text) {
            runCatching { transliterator.transliterate(text).trim() }.getOrDefault("")
        }.takeIf { it.isNotBlank() && !it.equals(text, ignoreCase = true) }
    }
}
