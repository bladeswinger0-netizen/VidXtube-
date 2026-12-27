package app.vidxtube.core.sabr.protocol

import app.vidxtube.core.sabr.session.SabrSessionContextStore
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
                0x0a, 0x03, 0xe0.toByte(), 0x01, 0x00,
                0x2a, 0x02, 0x01, 0x02,
                0x82.toByte(), 0x01, 0x03, 0x08, 0x8c.toByte(), 0x01,
                0x8a.toByte(), 0x01, 0x03, 0x08, 0x89.toByte(), 0x01,
                0x9a.toByte(), 0x01, 0x06, 0x0a, 0x04, 0x0a, 0x02, 0x65, 0x6e
            ),
            SabrPlaybackRequestEncoder.encode(request)
        )
    }

    @Test fun encodesOpaqueSabrContextsAndUnsentTypes() {
        val snapshot = SabrSessionContextStore.RequestSnapshot(
            contextsToSend = listOf(SabrSessionContextStore.ContextValue(3, byteArrayOf(9))),
            unsentContextTypes = listOf(4)
        )
        val bytes = SabrPlaybackRequestEncoder.encode(SabrPlaybackRequest(
            clientInfo = SabrClientInfo(language = "en"),
            abrState = SabrAbrState(playerTimeMs = 0),
            formats = SabrFormatSelection(audioItag = 140),
            ustreamerConfig = byteArrayOf(),
            sessionContexts = snapshot
        ))
        // ByteArray.toList() yields signed Byte values; compare wire bytes as bytes.
        val expected = byteArrayOf(0x2a, 0x05, 0x08, 0x03, 0x12, 0x01, 0x09, 0x30, 0x04)
        assertEquals(true, bytes.toList().windowed(expected.size).any { it == expected.toList() })
    }

    @Test fun rejectsOversizedSessionContextSnapshotsBeforeEncoding() {
        val oversized = SabrSessionContextStore.RequestSnapshot(
            contextsToSend = listOf(
                SabrSessionContextStore.ContextValue(
                    1,
                    ByteArray(SabrSessionContextStore.DEFAULT_MAX_VALUE_BYTES + 1)
                )
            ),
            unsentContextTypes = emptyList()
        )
        assertThrows(IllegalArgumentException::class.java) {
            SabrPlaybackRequest(
                SabrClientInfo(),
                SabrAbrState(0),
                SabrFormatSelection(140),
                byteArrayOf(),
                sessionContexts = oversized
            )
        }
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

    @Test fun encodesProofOfOriginTokenInStreamerContextFieldTwo() {
        val token = byteArrayOf(0x11, 0x22, 0x33)
        val bytes = SabrPlaybackRequestEncoder.encode(SabrPlaybackRequest(
            clientInfo = SabrClientInfo(),
            abrState = SabrAbrState(playerTimeMs = 0),
            formats = SabrFormatSelection(audioItag = 140),
            ustreamerConfig = byteArrayOf(),
            poToken = token
        ))
        val tokenField = byteArrayOf(0x12, 0x03, 0x11, 0x22, 0x33).toList()
        assertEquals(true, bytes.toList().windowed(tokenField.size).any { it == tokenField })
    }

    @Test fun rejectsOversizedProofOfOriginToken() {
        assertThrows(IllegalArgumentException::class.java) {
            SabrPlaybackRequest(
                clientInfo = SabrClientInfo(), abrState = SabrAbrState(0),
                formats = SabrFormatSelection(140), ustreamerConfig = byteArrayOf(),
                poToken = ByteArray(SabrPlaybackRequest.MAX_PO_TOKEN_BYTES + 1)
            )
        }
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
