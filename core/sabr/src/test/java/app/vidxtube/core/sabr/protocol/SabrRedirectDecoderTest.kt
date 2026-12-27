package app.vidxtube.core.sabr.protocol

import app.vidxtube.core.network.UmpPart
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SabrRedirectDecoderTest {
    private fun encoded(url: String): ByteArray {
        val bytes = url.toByteArray(Charsets.UTF_8)
        require(bytes.size < 128)
        return byteArrayOf(0x0a, bytes.size.toByte()) + bytes
    }

    @Test fun decodesAndPreservesHttpsRedirectWithoutFollowingIt() {
        val url = "https://media.example.test/path?sig=opaque"
        val decoded = SabrRedirectDecoder.decode(encoded(url))
        assertEquals(url, decoded.url)
    }

    @Test fun rejectsNonHttpSchemesMissingHostsAndUserInfo() {
        listOf(
            "file:///tmp/media",
            "https:///missing-host",
            "https://user:pass@media.example.test/path"
        ).forEach { value ->
            assertThrows(IllegalArgumentException::class.java) {
                SabrRedirectDecoder.decode(encoded(value))
            }
        }
    }

    @Test fun rejectsMissingTruncatedInvalidUtf8AndOversizedPayloads() {
        assertThrows(IllegalArgumentException::class.java) {
            SabrRedirectDecoder.decode(byteArrayOf())
        }
        assertThrows(IllegalArgumentException::class.java) {
            SabrRedirectDecoder.decode(byteArrayOf(0x0a, 0x04, 0x68, 0x74))
        }
        assertThrows(Exception::class.java) {
            SabrRedirectDecoder.decode(byteArrayOf(0x0a, 0x01, 0xff.toByte()))
        }
        assertThrows(IllegalArgumentException::class.java) {
            SabrRedirectDecoder.decode(encoded("https://a.test"), maxPayloadBytes = 2)
        }
    }

    @Test fun dispatcherReturnsTypedRedirectMetadata() {
        val url = "https://media.example.test/next"
        val decoded = UmpProtocolDecoder.decode(UmpPart(43, encoded(url)))
        assertTrue(decoded is DecodedSabrRedirect)
        assertEquals(url, (decoded as DecodedSabrRedirect).metadata.url)
    }
}
