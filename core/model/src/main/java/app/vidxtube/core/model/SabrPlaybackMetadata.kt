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
    val requiresProofOfOriginToken: Boolean
) {
    fun streamerConfigBase64(): String? = encodedStreamerConfig

    override fun toString(): String =
        "SabrPlaybackMetadata(formats=${formats.size}, requiresProofOfOriginToken=$requiresProofOfOriginToken, endpoint=[REDACTED], config=[REDACTED])"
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
    val isDrc: Boolean
) {
    val isVideo: Boolean get() = mimeType?.startsWith("video/") == true || (width ?: 0) > 0
    val isAudio: Boolean get() = mimeType?.startsWith("audio/") == true || (!isVideo && audioTrackId != null)
}
