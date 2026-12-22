package app.vidxtube.core.extractor

/**
 * Conservative compatibility checks for separately delivered DASH video/audio resources.
 * MIME aliases are normalized to their actual container family; unknown containers
 * are rejected rather than optimistically paired into a source Media3 may not decode.
 */
internal object MediaFormatCompatibility {
    private val mp4VideoCodecs = setOf("avc1", "avc3", "hev1", "hvc1", "av01")
    private val webmVideoCodecs = setOf("vp8", "vp9", "av01")
    private val mp4AudioCodecs = setOf("mp4a", "ac-3", "ec-3", "ac-4")
    private val webmAudioCodecs = setOf("opus", "vorbis")

    fun canMerge(
        videoMimeType: String?,
        audioMimeType: String?,
        videoCodec: String? = null,
        audioCodec: String? = null
    ): Boolean {
        val videoContainer = containerFamily(videoMimeType, "video") ?: return false
        val audioContainer = containerFamily(audioMimeType, "audio") ?: return false
        if (videoContainer != audioContainer) return false

        val allowedVideo = when (videoContainer) {
            "mp4" -> mp4VideoCodecs
            "webm" -> webmVideoCodecs
            "matroska" -> mp4VideoCodecs + webmVideoCodecs
            else -> emptySet()
        }
        val allowedAudio = when (audioContainer) {
            "mp4" -> mp4AudioCodecs
            "webm" -> webmAudioCodecs
            "matroska" -> mp4AudioCodecs + webmAudioCodecs
            else -> emptySet()
        }

        // Unknown codec labels are left to Media3's decoder capability checks. Known
        // codec/container contradictions are rejected before constructing a merged source.
        val videoFamily = codecFamily(videoCodec)
        val audioFamily = codecFamily(audioCodec)
        if (videoFamily != null && videoFamily !in allowedVideo) return false
        if (audioFamily != null && audioFamily !in allowedAudio) return false
        return true
    }

    private fun containerFamily(mimeType: String?, expectedMajor: String): String? {
        val value = mimeType ?: return null
        val major = value.substringBefore('/').trim().lowercase()
        if (major != expectedMajor) return null
        val subtype = value.substringAfter('/', "").substringBefore(';').trim().lowercase()
        return when (subtype) {
            "mp4", "mp4v-es", "mp4a-latm", "quicktime" -> "mp4"
            "webm" -> "webm"
            "matroska", "x-matroska" -> "matroska"
            else -> null
        }
    }

    private fun codecFamily(codec: String?): String? {
        val normalized = codec?.trim()?.lowercase()?.takeIf { it.isNotBlank() } ?: return null
        return when {
            normalized.startsWith("avc1") -> "avc1"
            normalized.startsWith("avc3") -> "avc3"
            normalized.startsWith("hev1") -> "hev1"
            normalized.startsWith("hvc1") -> "hvc1"
            normalized.startsWith("av01") -> "av01"
            normalized.startsWith("vp09") || normalized.startsWith("vp9") -> "vp9"
            normalized.startsWith("vp08") || normalized.startsWith("vp8") -> "vp8"
            normalized.startsWith("mp4a") -> "mp4a"
            normalized.startsWith("ac-3") -> "ac-3"
            normalized.startsWith("ec-3") -> "ec-3"
            normalized.startsWith("ac-4") -> "ac-4"
            normalized.startsWith("opus") -> "opus"
            normalized.startsWith("vorbis") -> "vorbis"
            else -> null
        }
    }
}
