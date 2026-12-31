package app.vidxtube.core.sabr.session

import app.vidxtube.core.model.SabrPlaybackFormat
import app.vidxtube.core.model.SabrPlaybackMetadata
import app.vidxtube.core.sabr.media.SabrUmpResponseProcessor
import app.vidxtube.core.sabr.protocol.SabrClientInfo
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SabrPlaybackSessionCoordinatorTest {
    private val metadata = SabrPlaybackMetadata(
        endpoint = "https://example.invalid/sabr",
        encodedStreamerConfig = "AQID",
        formats = listOf(
            SabrPlaybackFormat(140, "audio/mp4", "mp4a.40.2", null, null, 128000, "default", "English", false),
            SabrPlaybackFormat(137, "video/mp4", "avc1.640028", 1920, 1080, 4000000, null, null, false)
        ),
        requiresProofOfOriginToken = true
    )

    @Test
    fun tokenRequiredWithoutSupportedProviderFailsBeforeNetwork() = runBlocking {
        val error = runCatching {
            SabrPlaybackSessionCoordinator(tokenProvider = null).start(
                videoId = "abcdefghijk",
                metadata = metadata,
                clientInfo = SabrClientInfo(clientName = 1, clientVersion = "test"),
                audioItag = 140,
                videoItag = 137,
                positionMs = 0,
                processor = SabrUmpResponseProcessor()
            )
        }.exceptionOrNull()
        assertTrue(error is SabrSessionUnavailableException)
    }

    @Test
    fun emptyProofTokenFailsClosedBeforeNetwork() = runBlocking {
        val error = runCatching {
            SabrPlaybackSessionCoordinator(tokenProvider = app.vidxtube.core.sabr.protocol.SabrPoTokenProvider {
                ByteArray(0)
            }).start(
                videoId = "abcdefghijk",
                metadata = metadata,
                clientInfo = SabrClientInfo(clientName = 1, clientVersion = "test"),
                audioItag = 140,
                videoItag = 137,
                positionMs = 0,
                processor = SabrUmpResponseProcessor()
            )
        }.exceptionOrNull()
        assertTrue(error is SabrSessionUnavailableException)
    }

    @Test
    fun oversizedProofTokenFailsClosedBeforeNetwork() = runBlocking {
        val error = runCatching {
            SabrPlaybackSessionCoordinator(tokenProvider = app.vidxtube.core.sabr.protocol.SabrPoTokenProvider {
                ByteArray(app.vidxtube.core.sabr.protocol.SabrPlaybackRequest.MAX_PO_TOKEN_BYTES + 1)
            }).start(
                videoId = "abcdefghijk",
                metadata = metadata,
                clientInfo = SabrClientInfo(clientName = 1, clientVersion = "test"),
                audioItag = 140,
                videoItag = 137,
                positionMs = 0,
                processor = SabrUmpResponseProcessor()
            )
        }.exceptionOrNull()
        assertTrue(error is SabrSessionUnavailableException)
    }

    @Test
    fun providerTokenBufferIsWipedAfterCoordinatorTakesOwnership() = runBlocking {
        val supplied = byteArrayOf(0x12, 0x34, 0x56)
        val invalidConfig = SabrPlaybackMetadata(
            endpoint = metadata.endpoint,
            encodedStreamerConfig = "not-base64",
            formats = metadata.formats,
            requiresProofOfOriginToken = metadata.requiresProofOfOriginToken
        )
        val error = runCatching {
            SabrPlaybackSessionCoordinator(tokenProvider = app.vidxtube.core.sabr.protocol.SabrPoTokenProvider {
                supplied
            }).start(
                videoId = "abcdefghijk",
                metadata = invalidConfig,
                clientInfo = SabrClientInfo(clientName = 1, clientVersion = "test"),
                audioItag = 140,
                videoItag = 137,
                positionMs = 0,
                processor = SabrUmpResponseProcessor()
            )
        }.exceptionOrNull()
        assertTrue(error is SabrSessionUnavailableException)
        assertTrue("Provider-owned token buffer must be wiped", supplied.all { it == 0.toByte() })
    }

    @Test
    fun providerTokenBufferIsWipedWhenProviderReturnsInvalidSize() = runBlocking {
        val supplied = ByteArray(app.vidxtube.core.sabr.protocol.SabrPlaybackRequest.MAX_PO_TOKEN_BYTES + 1) { 7 }
        val error = runCatching {
            SabrPlaybackSessionCoordinator(tokenProvider = app.vidxtube.core.sabr.protocol.SabrPoTokenProvider {
                supplied
            }).start(
                videoId = "abcdefghijk",
                metadata = metadata,
                clientInfo = SabrClientInfo(clientName = 1, clientVersion = "test"),
                audioItag = 140,
                videoItag = 137,
                positionMs = 0,
                processor = SabrUmpResponseProcessor()
            )
        }.exceptionOrNull()
        assertTrue(error is SabrSessionUnavailableException)
        assertTrue("Invalid provider token buffer must also be wiped", supplied.all { it == 0.toByte() })
    }

    @Test
    fun nextRequestPolicyCannotSwitchActiveVideoIdentity() {
        SabrSessionVideoIdentity.validate("abcdefghijk", null)
        SabrSessionVideoIdentity.validate("abcdefghijk", "abcdefghijk")
        val error = runCatching {
            SabrSessionVideoIdentity.validate("abcdefghijk", "lmnopqrstuv")
        }.exceptionOrNull()
        assertTrue(error is SabrSessionUnavailableException)
    }

    @Test
    fun malformedActiveVideoIdentityIsRejected() {
        val error = runCatching {
            SabrSessionVideoIdentity.validate("short", null)
        }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
    }

    @Test
    fun metadataStringDoesNotExposeEndpointOrConfig() {
        val rendered = metadata.toString()
        assertTrue(!rendered.contains("example.invalid"))
        assertTrue(!rendered.contains("AQID"))
        assertTrue(rendered.contains("[REDACTED]"))
    }
}
