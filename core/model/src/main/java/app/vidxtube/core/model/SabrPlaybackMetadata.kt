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
    val durationMs: Long? = null,
    val isDynamic: Boolean = false,
    val videoId: String? = null,
    val clientNameId: Int? = null,
    val clientVersion: String? = null,
    val requestUserAgent: String? = null,
    val requestOrigin: String? = null,
    poToken: ByteArray? = null
) {
    private var proofToken: ByteArray? = poToken?.copyOf()

    fun streamerConfigBase64(): String? = encodedStreamerConfig

    @Synchronized
    fun hasProofToken(): Boolean = proofToken?.isNotEmpty() == true

    /** Transfers one copy and immediately wipes this object's private buffer. */
    @Synchronized
    fun takePoToken(): ByteArray? {
        val owned = proofToken ?: return null
        proofToken = null
        return owned.copyOf().also { owned.fill(0) }
    }

    /** Wipes any token that was not consumed, including abandoned registry entries. */
    @Synchronized
    fun clearProofToken() {
        proofToken?.fill(0)
        proofToken = null
    }

    override fun toString(): String =
        "SabrPlaybackMetadata(videoId=$videoId, formats=${formats.size}, durationMs=$durationMs, isDynamic=$isDynamic, requiresProofOfOriginToken=$requiresProofOfOriginToken, poTokenPresent=${hasProofToken()}, endpoint=[REDACTED], config=[REDACTED])"
}

/** Inclusive byte range from DASH or UMP initialization/index metadata. */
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
    val indexRange: SabrPlaybackByteRange? = null,
    /** UMP FORMAT_INITIALIZATION_METADATA timeline fields, when advertised. */
    val endSegmentNum: Long? = null,
    val endTimeTicks: Long? = null,
    val endTimeTimescale: Long? = null,
    val clipId: String? = null
) {
    val isVideo: Boolean get() = mimeType?.startsWith("video/") == true || (width ?: 0) > 0
    val isAudio: Boolean get() = mimeType?.startsWith("audio/") == true || (!isVideo && audioTrackId != null)
}
