package app.vidxtube.core.sabr.protocol

import app.vidxtube.core.network.UmpPart

/**
 * Typed, metadata-only view of UMP parts.
 *
 * Media payloads and unimplemented control parts remain opaque. This layer
 * deliberately does not infer session state or turn UMP bytes into a media URL.
 */
sealed interface DecodedUmpPart {
    val typeId: Int
}

data class DecodedMediaHeader(
    val metadata: MediaHeaderMetadata
) : DecodedUmpPart {
    override val typeId: Int = UmpPartType.MEDIA_HEADER.id
}

data class DecodedMediaEnd(
    val metadata: MediaEndMetadata
) : DecodedUmpPart {
    override val typeId: Int = UmpPartType.MEDIA_END.id
}

data class DecodedReloadPlayerResponse(
    val metadata: ReloadPlaybackContextMetadata
) : DecodedUmpPart {
    override val typeId: Int = UmpPartType.RELOAD_PLAYER_RESPONSE.id
}

data class DecodedSabrContextUpdate(
    val metadata: SabrContextUpdate
) : DecodedUmpPart {
    override val typeId: Int = UmpPartType.SABR_CONTEXT_UPDATE.id
}

data class DecodedLiveMetadata(
    val metadata: SabrLiveMetadata
) : DecodedUmpPart {
    override val typeId: Int = UmpPartType.LIVE_METADATA.id
}

data class DecodedSabrSeek(
    val metadata: SabrSeekMetadata
) : DecodedUmpPart {
    override val typeId: Int = UmpPartType.SABR_SEEK.id
}

data class DecodedSabrError(
    val metadata: SabrErrorMetadata
) : DecodedUmpPart {
    override val typeId: Int = UmpPartType.SABR_ERROR.id
}

data class DecodedSabrRedirect(
    val metadata: SabrRedirectMetadata
) : DecodedUmpPart {
    override val typeId: Int = UmpPartType.SABR_REDIRECT.id
}

data class DecodedNextRequestPolicy(
    val metadata: NextRequestPolicyMetadata
) : DecodedUmpPart {
    override val typeId: Int = UmpPartType.NEXT_REQUEST_POLICY.id
}

data class DecodedRequestCancellationPolicy(
    val metadata: RequestCancellationPolicyMetadata
) : DecodedUmpPart {
    override val typeId: Int = UmpPartType.REQUEST_CANCELLATION_POLICY.id
}

data class DecodedPlaybackStartPolicy(
    val metadata: PlaybackStartPolicyMetadata
) : DecodedUmpPart {
    override val typeId: Int = UmpPartType.PLAYBACK_START_POLICY.id
}

data class DecodedAllowedCachedFormats(
    val metadata: AllowedCachedFormatsMetadata
) : DecodedUmpPart {
    override val typeId: Int = UmpPartType.ALLOWED_CACHED_FORMATS.id
}

data class DecodedFormatSelectionConfig(
    val metadata: FormatSelectionConfigMetadata
) : DecodedUmpPart {
    override val typeId: Int = UmpPartType.FORMAT_SELECTION_CONFIG.id
}

data class DecodedSelectableFormats(
    val metadata: SelectableFormatsMetadata
) : DecodedUmpPart {
    override val typeId: Int = UmpPartType.SELECTABLE_FORMATS.id
}

data class DecodedFormatInitialization(
    val metadata: FormatInitializationMetadata
) : DecodedUmpPart {
    override val typeId: Int = UmpPartType.FORMAT_INITIALIZATION_METADATA.id
}

data class DecodedRequestIdentifier(
    val metadata: RequestIdentifierMetadata
) : DecodedUmpPart {
    override val typeId: Int = UmpPartType.REQUEST_IDENTIFIER.id
}

data class DecodedStreamProtectionStatus(
    val metadata: StreamProtectionStatusMetadata
) : DecodedUmpPart {
    override val typeId: Int = UmpPartType.STREAM_PROTECTION_STATUS.id
}

data class DecodedPrewarmConnection(
    val metadata: PrewarmConnectionMetadata
) : DecodedUmpPart {
    override val typeId: Int = UmpPartType.PREWARM_CONNECTION.id
}

data class DecodedSnackbarMessage(
    val metadata: SnackbarMessageMetadata
) : DecodedUmpPart {
    override val typeId: Int = UmpPartType.SNACKBAR_MESSAGE.id
}

data class DecodedSabrContextSendingPolicy(
    val metadata: SabrContextSendingPolicyMetadata
) : DecodedUmpPart {
    override val typeId: Int = UmpPartType.SABR_CONTEXT_SENDING_POLICY.id
}

/** Payload is copied so callers cannot mutate the frame supplied to decode. */
data class OpaqueUmpPart(
    override val typeId: Int,
    val payload: ByteArray
) : DecodedUmpPart

object UmpProtocolDecoder {
    /**
     * Dispatches known metadata parts to bounded decoders.
     * MEDIA, CONFIG, directives and unknown IDs are preserved as opaque bytes.
     */
    fun decode(part: UmpPart): DecodedUmpPart =
        when (UmpPartType.fromId(part.type)) {
            UmpPartType.PREWARM_CONNECTION ->
                DecodedPrewarmConnection(PrewarmConnectionDecoder.decode(part.payload))

            UmpPartType.SNACKBAR_MESSAGE ->
                DecodedSnackbarMessage(SnackbarMessageDecoder.decode(part.payload))

            UmpPartType.LIVE_METADATA ->
                DecodedLiveMetadata(SabrLiveMetadataDecoder.decode(part.payload))

            UmpPartType.SABR_SEEK ->
                DecodedSabrSeek(SabrSeekDecoder.decode(part.payload))

            UmpPartType.MEDIA_HEADER ->
                DecodedMediaHeader(MediaHeaderDecoder.decode(part.payload))

            UmpPartType.MEDIA_END ->
                DecodedMediaEnd(MediaEndDecoder.decode(part.payload))

            UmpPartType.RELOAD_PLAYER_RESPONSE ->
                DecodedReloadPlayerResponse(ReloadPlaybackContextDecoder.decode(part.payload))

            UmpPartType.SABR_CONTEXT_UPDATE ->
                DecodedSabrContextUpdate(SabrContextUpdateDecoder.decode(part.payload))

            UmpPartType.SABR_ERROR ->
                DecodedSabrError(SabrErrorDecoder.decode(part.payload))

            UmpPartType.SABR_REDIRECT ->
                DecodedSabrRedirect(SabrRedirectDecoder.decode(part.payload))

            UmpPartType.NEXT_REQUEST_POLICY ->
                DecodedNextRequestPolicy(NextRequestPolicyDecoder.decode(part.payload))

            UmpPartType.REQUEST_CANCELLATION_POLICY ->
                DecodedRequestCancellationPolicy(RequestCancellationPolicyDecoder.decode(part.payload))

            UmpPartType.PLAYBACK_START_POLICY ->
                DecodedPlaybackStartPolicy(PlaybackStartPolicyDecoder.decode(part.payload))

            UmpPartType.ALLOWED_CACHED_FORMATS ->
                DecodedAllowedCachedFormats(AllowedCachedFormatsDecoder.decode(part.payload))

            UmpPartType.FORMAT_SELECTION_CONFIG ->
                DecodedFormatSelectionConfig(FormatSelectionConfigDecoder.decode(part.payload))

            UmpPartType.SELECTABLE_FORMATS ->
                DecodedSelectableFormats(SelectableFormatsDecoder.decode(part.payload))

            UmpPartType.FORMAT_INITIALIZATION_METADATA ->
                DecodedFormatInitialization(FormatInitializationMetadataDecoder.decode(part.payload))

            UmpPartType.REQUEST_IDENTIFIER ->
                DecodedRequestIdentifier(RequestIdentifierDecoder.decode(part.payload))

            UmpPartType.STREAM_PROTECTION_STATUS ->
                DecodedStreamProtectionStatus(StreamProtectionStatusDecoder.decode(part.payload))

            UmpPartType.SABR_CONTEXT_SENDING_POLICY ->
                DecodedSabrContextSendingPolicy(SabrContextSendingPolicyDecoder.decode(part.payload))

            else -> OpaqueUmpPart(part.type, part.payload.copyOf())
        }
}
