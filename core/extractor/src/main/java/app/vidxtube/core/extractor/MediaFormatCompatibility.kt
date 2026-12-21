package app.vidxtube.core.extractor

/** Conservative MIME-container matching for separately delivered DASH tracks. */
internal object MediaFormatCompatibility {
    fun canMerge(videoMimeType: String?, audioMimeType: String?): Boolean {
        val videoSubtype = videoMimeType?.substringAfter('/', "")?.substringBefore(';')
            ?.trim()?.lowercase()?.takeIf { it.isNotBlank() } ?: return false
        val audioSubtype = audioMimeType?.substringAfter('/', "")?.substringBefore(';')
            ?.trim()?.lowercase()?.takeIf { it.isNotBlank() } ?: return false
        if (videoMimeType.substringBefore('/').trim().lowercase() != "video") return false
        if (audioMimeType.substringBefore('/').trim().lowercase() != "audio") return false
        return videoSubtype == audioSubtype
    }
}
