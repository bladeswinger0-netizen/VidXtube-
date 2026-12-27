package app.vidxtube.core.sabr.protocol

/** Typed UMP part 46. The opaque reload token is only passed to a player reloader. */
data class DecodedReloadPlayerResponse(
    val metadata: ReloadPlaybackContextMetadata
) : DecodedUmpPart {
    override val typeId: Int = UmpPartType.RELOAD_PLAYER_RESPONSE.id
}
