package app.vidxtube.core.sabr.session

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SabrTransportContractTest {
    @Test fun buildsProtobufPostAndSetsRequestNumberWithoutChangingOtherQueryValues() {
        val request = SabrTransportContract.buildRequest(
            "https://media.example.test/sabr?expire=123&sig=a%2Fb&rn=old",
            7,
            byteArrayOf(1, 2, 3)
        )
        assertEquals("POST", request.method)
        assertEquals(
            "https://media.example.test/sabr?expire=123&sig=a%2Fb&rn=7",
            request.url
        )
        assertEquals("application/x-protobuf", request.headers["content-type"])
        assertEquals("application/vnd.yt-ump", request.headers["accept"])
        assertEquals("identity", request.headers["accept-encoding"])
        assertArrayEquals(byteArrayOf(1, 2, 3), request.bodyCopy())
    }

    @Test fun requestBodyIsDefensivelyCopied() {
        val original = byteArrayOf(1, 2)
        val request = SabrTransportContract.buildRequest("https://media.example.test/sabr", 0, original)
        original[0] = 9
        val first = request.bodyCopy()
        first[1] = 9
        assertArrayEquals(byteArrayOf(1, 2), request.bodyCopy())
    }

    @Test fun rejectsInvalidUrlsAndOversizedOrEmptyBodies() {
        assertThrows(IllegalArgumentException::class.java) {
            SabrTransportContract.buildRequest("file:///tmp/a", 0, byteArrayOf(1))
        }
        assertThrows(IllegalArgumentException::class.java) {
            SabrTransportContract.buildRequest("https://user:pass@example.test/a", 0, byteArrayOf(1))
        }
        assertThrows(IllegalArgumentException::class.java) {
            SabrTransportContract.buildRequest("https://example.test/a#fragment", 0, byteArrayOf(1))
        }
        assertThrows(IllegalArgumentException::class.java) {
            SabrTransportContract.buildRequest("https://example.test/a", 0, byteArrayOf())
        }
        assertThrows(IllegalArgumentException::class.java) {
            SabrTransportContract.buildRequest("https://example.test/a", -1, byteArrayOf(1))
        }
    }

    @Test fun validatesSuccessfulUmpResponseAndRejectsRedirectsOrWrongMime() {
        SabrTransportContract.validateResponse(200, "application/vnd.yt-ump")
        SabrTransportContract.validateResponse(206, "application/vnd.yt-ump; charset=binary")
        assertThrows(IllegalArgumentException::class.java) {
            SabrTransportContract.validateResponse(302, "application/vnd.yt-ump")
        }
        assertThrows(IllegalArgumentException::class.java) {
            SabrTransportContract.validateResponse(403, "application/vnd.yt-ump")
        }
        assertThrows(IllegalArgumentException::class.java) {
            SabrTransportContract.validateResponse(200, "application/octet-stream")
        }
        assertThrows(IllegalArgumentException::class.java) {
            SabrTransportContract.validateResponse(200, null)
        }
    }

    @Test fun replacementRequestInvalidatesStaleCompletionAndCancellation() {
        val gate = SabrRequestGenerationGate()
        val first = gate.beginRequest()
        assertTrue(gate.isCurrent(first))
        val second = gate.beginRequest()
        assertFalse(gate.isCurrent(first))
        assertFalse(gate.complete(first))
        assertTrue(gate.isCurrent(second))
        assertTrue(gate.cancel(second))
        assertFalse(gate.isCurrent(second))
        assertFalse(gate.complete(second))
    }

    @Test fun requestNumbersAreMonotonicAndClearInvalidatesActiveTicket() {
        val gate = SabrRequestGenerationGate()
        val first = gate.beginRequest()
        val second = gate.beginRequest()
        assertEquals(0L, first.requestNumber)
        assertEquals(1L, second.requestNumber)
        gate.clear()
        assertFalse(gate.isCurrent(second))
        assertEquals(0L, gate.snapshot().nextRequestNumber)
        assertTrue(gate.snapshot().generation > second.generation)
    }
}
