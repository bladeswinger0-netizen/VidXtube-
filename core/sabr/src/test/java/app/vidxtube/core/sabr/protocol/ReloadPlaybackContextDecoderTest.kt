package app.vidxtube.core.sabr.protocol

import app.vidxtube.core.network.UmpPart
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ReloadPlaybackContextDecoderTest {
    @Test fun decodesNestedReloadTokenFromPart46() {
        val token = "reload-1".toByteArray()
        val params = byteArrayOf(0x0a, token.size.toByte()) + token
        val payload = byteArrayOf(0x0a, params.size.toByte()) + params
        val decoded = UmpProtocolDecoder.decode(UmpPart(46, payload))
        assertTrue(decoded is DecodedReloadPlayerResponse)
        assertEquals("reload-1", (decoded as DecodedReloadPlayerResponse).metadata.token)
    }

    @Test fun rejectsMissingNestedParamsAndMissingToken() {
        assertThrows(IllegalArgumentException::class.java) {
            ReloadPlaybackContextDecoder.decode(byteArrayOf())
        }
        assertThrows(IllegalArgumentException::class.java) {
            ReloadPlaybackContextDecoder.decode(byteArrayOf(0x0a, 0x00))
        }
    }

    @Test fun redactsTokenFromMetadataString() {
        val metadata = ReloadPlaybackContextMetadata("secret-reload-token")
        assertTrue(metadata.toString().contains("<redacted>"))
        assertTrue(!metadata.toString().contains("secret-reload-token"))
    }

    @Test fun rejectsOversizedToken() {
        val token = ByteArray(ReloadPlaybackContextMetadata.MAX_TOKEN_BYTES + 1) { 0x61 }
        val params = byteArrayOf(0x0a, 0x81.toByte(), 0x20) + token
        val payload = byteArrayOf(0x0a, 0x83.toByte(), 0x20) + params
        assertThrows(IllegalArgumentException::class.java) {
            ReloadPlaybackContextDecoder.decode(payload)
        }
    }
}
