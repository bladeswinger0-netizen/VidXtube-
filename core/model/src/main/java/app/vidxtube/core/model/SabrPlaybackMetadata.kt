package app.vidxtube.core.model

/**
 * Ephemeral SABR metadata extracted from the real DASH manifest.
 * Endpoint and opaque streamer configuration must remain in memory and must
 * never be logged or persisted.
 */
class SabrPlaybackMetadata(
    val endpoint: String,
    private val encodedStreamerConfig: String?,
    val formats: List<SabrPlaybackFormat>,
    val requiresProofOfOriginToken: Boolean,
    /** DASH presentation duration, when the MPD declares a static duration. */
    val durationMs: Long? = null,
    /** Live/dynamic MPDs must not be treated as finite VOD timelines. */
    val isDynamic: Boolean = false
) {
    fun streamerConfigBase64(): String? = encodedStreamerConfig

    override fun toString(): String =
        "SabrPlaybackMetadata(formats=${formats.size}, durationMs=$durationMs, isDynamic=$isDynamic, requiresProofOfOriginToken=$requiresProofOfOriginToken, endpoint=[REDACTED], config=[REDACTED])"
}

/** Inclusive byte range from DASH initialization or index metadata. */
data class SabrPlaybackByteRange(val start: Long, val end: Long) {
    init {
        require(start >= 0L && end >= start) { "Invalid SABR byte range" }
    }
}

data class SabrPlaybackFormat(
    val itag: Int,
    val mimeType: String?,
    val codecs: String?,
    val width: Int?,
    val height: Int?,
    val bitrate: Int?,
    val audioTrackId: String?,
    val language: String?,
    val isDrc: Boolean,
    val quality: String? = null,
    val qualityLabel: String? = null,
    val durationMs: Long? = null,
    val audioChannels: Int? = null,
    val sampleRate: Int? = null,
    val lastModified: Long? = null,
    val xtags: String? = null,
    val initializationRange: SabrPlaybackByteRange? = null,
    val indexRange: SabrPlaybackByteRange? = null
) {
    val isVideo: Boolean get() = mimeType?.startsWith("video/") == true || (width ?: 0) > 0
    val isAudio: Boolean get() = mimeType?.startsWith("audio/") == true || (!isVideo && audioTrackId != null)
}
