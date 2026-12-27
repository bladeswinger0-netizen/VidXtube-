package app.vidxtube.core.sabr.protocol

import app.vidxtube.core.sabr.session.SabrSessionContextStore

/**
 * Minimal schema-backed VideoPlaybackAbrRequest encoder.
 *
 * Only fields whose wire numbers and meanings are documented by the upstream
 * googlevideo proto definitions are emitted. Credentials, cookies, server
 * contexts, policy directives and undocumented fields are intentionally absent.
 */
data class SabrClientInfo(
    val language: String? = null,
    val deviceMake: String? = null,
    val deviceModel: String? = null,
    val clientName: Int? = null,
    val clientVersion: String? = null,
    val osName: String? = null,
    val osVersion: String? = null
)

data class SabrAbrState(
    val playerTimeMs: Long,
    val viewportWidth: Int? = null,
    val viewportHeight: Int? = null,
    val playbackRate: Float? = null
) {
    init {
        require(playerTimeMs >= 0) { "playerTimeMs must not be negative" }
        require(viewportWidth == null || viewportWidth > 0) { "viewportWidth must be positive" }
        require(viewportHeight == null || viewportHeight > 0) { "viewportHeight must be positive" }
        require(playbackRate == null || playbackRate.isFinite() && playbackRate > 0f) {
            "playbackRate must be finite and positive"
        }
    }
}

data class SabrFormatSelection(
    val audioItag: Int,
    val videoItag: Int? = null
) {
    init {
        require(audioItag > 0) { "audioItag must be positive" }
        require(videoItag == null || videoItag > 0) { "videoItag must be positive" }
    }
}

data class SabrPlaybackRequest(
    val clientInfo: SabrClientInfo,
    val abrState: SabrAbrState,
    val formats: SabrFormatSelection,
    /** Exact decoded bytes of video_playback_ustreamer_config, not its Base64 text. */
    val ustreamerConfig: ByteArray,
    val maxEncodedBytes: Int = DEFAULT_MAX_ENCODED_BYTES,
    /** Opaque session contexts only; playback cookies are excluded. */
    val sessionContexts: SabrSessionContextStore.RequestSnapshot? = null,
    /** Optional raw proof-of-origin token bytes supplied by an external minting provider. */
    val poToken: ByteArray? = null
) {
    init {
        require(maxEncodedBytes in 1..DEFAULT_MAX_ENCODED_BYTES) {
            "maxEncodedBytes must be between 1 and $DEFAULT_MAX_ENCODED_BYTES"
        }
        require(ustreamerConfig.size <= MAX_USTREAMER_CONFIG_BYTES) {
            "UStreamer config exceeds configured limit"
        }
        require(poToken == null || poToken.isNotEmpty() && poToken.size <= MAX_PO_TOKEN_BYTES) {
            "Proof-of-origin token exceeds configured limit"
        }
        sessionContexts?.let { snapshot ->
            require(snapshot.contextsToSend.size <= SabrSessionContextStore.DEFAULT_MAX_CONTEXT_TYPES)
            require(snapshot.unsentContextTypes.size <= SabrSessionContextStore.DEFAULT_MAX_CONTEXT_TYPES)
            require((snapshot.contextsToSend.map { it.type } + snapshot.unsentContextTypes).all { it >= 0 })
            require(snapshot.contextsToSend.all { it.value.size <= SabrSessionContextStore.DEFAULT_MAX_VALUE_BYTES })
            require(snapshot.contextsToSend.sumOf { it.value.size } <= SabrSessionContextStore.DEFAULT_MAX_TOTAL_VALUE_BYTES)
        }
    }

    companion object {
        const val DEFAULT_MAX_ENCODED_BYTES = 1024 * 1024
        const val MAX_USTREAMER_CONFIG_BYTES = 256 * 1024
        const val MAX_PO_TOKEN_BYTES = 16 * 1024
    }
}

/**
 * Encodes the verified subset of VideoPlaybackAbrRequest (proto2).
 *
 * Field numbers are from:
 * - video_playback_abr_request.proto
 * - client_abr_state.proto
 * - streamer_context.proto
 * - misc/common.proto (FormatId)
 *
 * This creates the protobuf POST body, not an outer UMP frame.
 */
object SabrPlaybackRequestEncoder {
    fun encode(request: SabrPlaybackRequest): ByteArray {
        val writer = BoundedProtoWriter(request.maxEncodedBytes)

        val abr = BoundedProtoWriter(request.maxEncodedBytes)
        abr.int64(28, request.abrState.playerTimeMs)
        request.abrState.viewportWidth?.let { abr.int32(18, it) }
        request.abrState.viewportHeight?.let { abr.int32(19, it) }
        request.abrState.playbackRate?.let { abr.float32(35, it) }
        writer.message(1, abr.toByteArray())

        if (request.ustreamerConfig.isNotEmpty()) {
            writer.bytes(5, request.ustreamerConfig)
        }

        val audioFormat = BoundedProtoWriter(64).apply {
            int32(1, request.formats.audioItag)
        }.toByteArray()
        writer.message(16, audioFormat)

        request.formats.videoItag?.let { itag ->
            val videoFormat = BoundedProtoWriter(64).apply { int32(1, itag) }.toByteArray()
            writer.message(17, videoFormat)
        }

        val clientInfo = BoundedProtoWriter(16 * 1024).apply {
            request.clientInfo.language?.let { string(1, it) }
            request.clientInfo.deviceMake?.let { string(12, it) }
            request.clientInfo.deviceModel?.let { string(13, it) }
            request.clientInfo.clientName?.let { int32(16, it) }
            request.clientInfo.clientVersion?.let { string(17, it) }
            request.clientInfo.osName?.let { string(18, it) }
            request.clientInfo.osVersion?.let { string(19, it) }
        }.toByteArray()
        val streamerContext = BoundedProtoWriter(request.maxEncodedBytes).apply {
            message(1, clientInfo)
            request.poToken?.let { bytes(2, it) }
            request.sessionContexts?.let { snapshot ->
                snapshot.contextsToSend.forEach { context ->
                    val encodedContext = BoundedProtoWriter(SabrSessionContextStore.DEFAULT_MAX_VALUE_BYTES + 32).apply {
                        int32(1, context.type)
                        bytes(2, context.value)
                    }.toByteArray()
                    message(5, encodedContext)
                }
                snapshot.unsentContextTypes.forEach { int32(6, it) }
            }
        }.toByteArray()
        writer.message(19, streamerContext)

        return writer.toByteArray()
    }
}

/** Small bounded protobuf wire writer; supports only wire types used above. */
internal class BoundedProtoWriter(private val maxBytes: Int) {
    private val output = java.io.ByteArrayOutputStream()

    init { require(maxBytes >= 0) }

    fun int32(field: Int, value: Int) {
        require(value >= 0) { "Negative int32 values are not supported by this request subset" }
        tag(field, 0)
        varint(value.toLong())
    }

    fun int64(field: Int, value: Long) {
        require(value >= 0) { "Negative int64 values are not supported by this request subset" }
        tag(field, 0)
        varint(value)
    }

    fun float32(field: Int, value: Float) {
        require(value.isFinite())
        tag(field, 5)
        val bits = value.toRawBits()
        writeByte(bits)
        writeByte(bits ushr 8)
        writeByte(bits ushr 16)
        writeByte(bits ushr 24)
    }

    fun string(field: Int, value: String) = bytes(field, value.toByteArray(Charsets.UTF_8))

    fun bytes(field: Int, value: ByteArray) {
        tag(field, 2)
        varint(value.size.toLong())
        write(value)
    }

    fun message(field: Int, value: ByteArray) = bytes(field, value)

    fun toByteArray(): ByteArray = output.toByteArray()

    private fun tag(field: Int, wire: Int) {
        require(field in 1..536_870_911)
        writeVarint((field.toLong() shl 3) or wire.toLong())
    }

    private fun varint(value: Long) {
        require(value >= 0)
        writeVarint(value)
    }

    private fun writeVarint(value: Long) {
        var remaining = value
        while (remaining and -128L != 0L) {
            writeByte(((remaining and 0x7f) or 0x80).toInt())
            remaining = remaining ushr 7
        }
        writeByte(remaining.toInt())
    }

    private fun writeByte(value: Int) {
        ensureCapacity(1)
        output.write(value and 0xff)
    }

    private fun write(value: ByteArray) {
        ensureCapacity(value.size)
        output.write(value)
    }

    private fun ensureCapacity(additional: Int) {
        require(additional >= 0 && output.size().toLong() + additional <= maxBytes.toLong()) {
            "Encoded protobuf exceeds configured limit"
        }
    }
}
