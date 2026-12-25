package app.vidxtube.core.model

import java.net.URI
import java.util.Locale

/** Rejects malformed, insecure or non-audio candidates before Swarlyx hands them to Media3. */
object AudioStreamHealthPolicy {
    fun isPlayableAudio(stream: StreamVariant): Boolean {
        if (!stream.isAudioOnly || stream.url.isBlank()) return false
        val uri = runCatching { URI(stream.url.trim()) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        if (uri.host.isNullOrBlank() || uri.rawUserInfo != null) return false
        if (uri.host.equals("localhost", ignoreCase = true)) return false
        val mime = stream.mimeType?.substringBefore(';')?.trim()?.lowercase(Locale.ROOT)
        if (mime != null && !mime.startsWith("audio/")) return false
        if (stream.audioUrl != null) return false
        return true
    }

    fun filterPlayableAudio(streams: List<StreamVariant>): List<StreamVariant> =
        streams.filter(::isPlayableAudio).distinctBy { it.url }
}
