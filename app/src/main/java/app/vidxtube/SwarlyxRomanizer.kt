package app.vidxtube

import android.os.Build
import androidx.annotation.RequiresApi
import java.text.Normalizer
import java.util.concurrent.ConcurrentHashMap

/**
 * Device-local romanization. API 29+ uses Android ICU for script transliteration.
 * API 26-28 safely remove diacritics from Latin-script text only; unsupported
 * scripts remain unchanged rather than being rendered as fabricated phonetics.
 */
internal object SwarlyxRomanizer {
    private val cache = ConcurrentHashMap<String, String>()

    fun romanize(text: String): String? {
        if (text.isBlank() || text.none { it.code > 0x7F }) return null
        val converted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching { romanizeWithIcu(text) }.getOrNull()
        } else null
        val result = converted ?: romanizeLatinFallback(text) ?: return null
        return cache.getOrPut(text) { result }
            .takeIf { it.isNotBlank() && !it.equals(text, ignoreCase = true) }
    }

    @RequiresApi(29)
    private fun romanizeWithIcu(text: String): String =
        android.icu.text.Transliterator.getInstance("Any-Latin; Latin-ASCII")
            .transliterate(text).trim()

    private fun romanizeLatinFallback(text: String): String? {
        val allowed = setOf(
            Character.UnicodeScript.LATIN,
            Character.UnicodeScript.COMMON,
            Character.UnicodeScript.INHERITED
        )
        if (text.any { Character.UnicodeScript.of(it.code) !in allowed }) return null
        return Normalizer.normalize(text, Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .trim()
            .takeIf(String::isNotBlank)
    }
}
