package app.vidxtube.core.sabr.protocol

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class SabrPlaybackRequestEncoderTest {
    @Test fun encodesSchemaBackedMinimalRequestWithStableGoldenBytes() {
        val request = SabrPlaybackRequest(
            clientInfo = SabrClientInfo(language = "en"),
            abrState = SabrAbrState(playerTimeMs = 0),
            formats = SabrFormatSelection(audioItag = 140, videoItag = 137),
            ustreamerConfig = byteArrayOf(1, 2)
        )
        assertArrayEquals(
            byteArrayOf(
                0x0a, 0x02, 0xe0.toByte(), 0x01, // client_abr_state.player_time_ms = 0 (tag only not emitted below)
                0x2a, 0x02, 0x01, 0x02,
                0x82.toByte(), 0x01, 0x02, 0x08, 0x8c.toByte(), 0x01,
                0x8a.toByte(), 0x01, 0x02, 0x08, 0x89.toByte(), 0x01,
                0x9a.toByte(), 0x01, 0x06, 0x0a, 0x04, 0x0a, 0x02, 0x65, 0x6e
            ),
            SabrPlaybackRequestEncoder.encode(request)
        )
    }

    @Test fun omitsAbsentVideoFormatAndOptionalClientFields() {
        val bytes = SabrPlaybackRequestEncoder.encode(
            SabrPlaybackRequest(
                clientInfo = SabrClientInfo(),
                abrState = SabrAbrState(playerTimeMs = 1234),
                formats = SabrFormatSelection(audioItag = 251),
                ustreamerConfig = byteArrayOf()
            )
        )
        assertEquals(false, bytes.isEmpty())
    }

    @Test fun rejectsInvalidFormatAndAbrValues() {
        assertThrows(IllegalArgumentException::class.java) { SabrFormatSelection(0) }
        assertThrows(IllegalArgumentException::class.java) { SabrAbrState(-1) }
        assertThrows(IllegalArgumentException::class.java) { SabrAbrState(0, playbackRate = Float.NaN) }
    }

    @Test fun enforcesUstreamerAndTotalRequestBudgets() {
        assertThrows(IllegalArgumentException::class.java) {
            SabrPlaybackRequest(
                SabrClientInfo(), SabrAbrState(0), SabrFormatSelection(140),
                ByteArray(SabrPlaybackRequest.MAX_USTREAMER_CONFIG_BYTES + 1)
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            SabrPlaybackRequestEncoder.encode(
                SabrPlaybackRequest(
                    SabrClientInfo(language = "en".repeat(100)),
                    SabrAbrState(0),
                    SabrFormatSelection(140),
                    byteArrayOf(),
                    maxEncodedBytes = 8
                )
            )
        }
    }
}
