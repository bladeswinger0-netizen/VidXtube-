package app.vidxtube.core.sabr.protocol

/**
 * Supplies a fresh Proof-of-Origin token for one video playback session.
 * Implementations must use a supported token-minting flow. Tokens are opaque,
 * short-lived credentials: keep them in memory only and never log or persist them.
 * Returning null means no supported token is available; callers must not fabricate
 * a token or silently substitute one from another video.
 */
fun interface SabrPoTokenProvider {
    suspend fun mintFor(videoId: String): ByteArray?
}
