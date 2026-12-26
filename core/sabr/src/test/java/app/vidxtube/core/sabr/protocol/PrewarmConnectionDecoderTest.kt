package app.vidxtube.core.sabr.protocol

import app.vidxtube.core.network.UmpPart
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class PrewarmConnectionDecoderTest {
    private fun payload(url: String): ByteArray {
        val bytes = url.toByteArray(Charsets.UTF_8)
        require(bytes.size < 128)
        return byteArrayOf(0x0a, bytes.size.toByte()) + bytes
    }

    @Test fun decodesHttpUrlAsMetadataOnly() {
        val url = "https://media.example.test/prewarm"
        assertEquals(url, PrewarmConnectionDecoder.decode(payload(url)).url)
        val decoded = UmpProtocolDecoder.decode(UmpPart(65, payload(url)))
        assertTrue(decoded is DecodedPrewarmConnection)
        assertEquals(url, (decoded as DecodedPrewarmConnection).metadata.url)
    }

    @Test fun allowsAbsentUrlAndSkipsUnknownFields() {
        assertEquals(null, PrewarmConnectionDecoder.decode(byteArrayOf()).url)
        assertEquals("https://a.test", PrewarmConnectionDecoder.decode(
            byteArrayOf(0x10, 0x01, 0x0a, 0x0e) + "https://a.test".toByteArray()
        ).url)
    }

    @Test fun rejectsZeroAndFieldZeroTags() {
        assertThrows(IllegalArgumentException::class.java) {
            PrewarmConnectionDecoder.decode(byteArrayOf(0x00))
        }
        assertThrows(IllegalArgumentException::class.java) {
            PrewarmConnectionDecoder.decode(byteArrayOf(0x01))
        }
    }

    @Test fun rejectsInvalidSchemeHostUserInfoTruncationAndOversize() {
        listOf("file:///tmp/x", "https:///missing", "https://user:pass@a.test/x").forEach {
            assertThrows(IllegalArgumentException::class.java) {
                PrewarmConnectionDecoder.decode(payload(it))
            }
        }
        assertThrows(IllegalArgumentException::class.java) {
            PrewarmConnectionDecoder.decode(byteArrayOf(0x0a, 0x05, 0x68))
        }
        assertThrows(IllegalArgumentException::class.java) {
            PrewarmConnectionDecoder.decode(payload("https://a.test"), maxPayloadBytes = 2)
        }
    }
}
