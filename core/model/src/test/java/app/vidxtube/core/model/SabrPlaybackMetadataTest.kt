package app.vidxtube.core.model

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SabrPlaybackMetadataTest {
    private fun metadata(token: ByteArray?) = SabrPlaybackMetadata(
        endpoint = "https://rr1---sn.googlevideo.com/videoplayback",
        encodedStreamerConfig = "AQ==",
        formats = emptyList(),
        requiresProofOfOriginToken = token != null,
        poToken = token
    )

    @Test
    fun takePoTokenTransfersOneCopyAndWipesMetadataOwnership() {
        val supplied = byteArrayOf(1, 2, 3, 4)
        val value = metadata(supplied)
        assertTrue(value.hasProofToken())
        val transferred = value.takePoToken()
        assertArrayEquals(byteArrayOf(1, 2, 3, 4), transferred)
        assertFalse(value.hasProofToken())
        assertNull(value.takePoToken())
        assertArrayEquals(byteArrayOf(1, 2, 3, 4), supplied)
    }

    @Test
    fun clearProofTokenMakesTokenUnavailable() {
        val value = metadata(byteArrayOf(7, 8, 9))
        value.clearProofToken()
        assertFalse(value.hasProofToken())
        assertNull(value.takePoToken())
    }

    @Test
    fun absentOptionalTokenIsAllowedButNotReportedAsPresent() {
        val value = metadata(null)
        assertFalse(value.hasProofToken())
        assertNull(value.takePoToken())
    }
}
