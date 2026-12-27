package app.vidxtube.core.sabr.protocol

/** The first byte identifies the MEDIA_HEADER completed by this MEDIA_END part. */
data class MediaEndMetadata(
    val headerId: Int,
    /** Any trailing bytes are retained, not interpreted. */
    val trailingPayload: ByteArray
)

/**
 * Decodes the UMP MEDIA_END envelope. The payload starts with an unsigned
 * header ID; the remainder is preserved for forward compatibility.
 */
object MediaEndDecoder {
    const val DEFAULT_MAX_PAYLOAD_BYTES = 1024 * 1024

    fun decode(payload: ByteArray, maxPayloadBytes: Int = DEFAULT_MAX_PAYLOAD_BYTES): MediaEndMetadata {
        require(maxPayloadBytes >= 1) { "maxPayloadBytes must be at least one" }
        require(payload.size <= maxPayloadBytes) { "MEDIA_END payload exceeds configured limit" }
        require(payload.isNotEmpty()) { "MEDIA_END payload is missing its header ID" }
        return MediaEndMetadata(
            headerId = payload[0].toInt() and 0xff,
            trailingPayload = payload.copyOfRange(1, payload.size)
        )
    }
}
