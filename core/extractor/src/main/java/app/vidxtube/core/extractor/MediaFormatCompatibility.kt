package app.vidxtube.core.extractor

/** Conservative MIME-container matching for separately delivered DASH tracks. */
internal object MediaFormatCompatibility {
    fun canMerge(videoMimeType: String?, audioMimeType: String?): Boolean {
        val videoType = videoMimeType ?: return false
        val audioType = audioMimeType ?: return false
        val videoSubtype = videoType.substringAfter('/', "").substringBefore(';')
            .trim().lowercase().takeIf { it.isNotBlank() } ?: return false
        val audioSubtype = audioType.substringAfter('/', "").substringBefore(';')
            .trim().lowercase().takeIf { it.isNotBlank() } ?: return false
        if (videoType.substringBefore('/').trim().lowercase() != "video") return false
        if (audioType.substringBefore('/').trim().lowercase() != "audio") return false
        return videoSubtype == audioSubtype
    }
}
