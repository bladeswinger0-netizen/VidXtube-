package app.vidxtube.core.player

import app.vidxtube.core.model.SabrPlaybackMetadata
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SabrPlaybackRegistryTest {
    private fun metadata() = SabrPlaybackMetadata(
        endpoint = "https://rr1---sn.googlevideo.com/videoplayback",
        encodedStreamerConfig = "AQ==",
        formats = emptyList(),
        requiresProofOfOriginToken = false,
        poToken = byteArrayOf(1, 2, 3)
    )

    @Test fun takeRemovesEntryAndTransfersMetadataOwnership() {
        SabrPlaybackRegistry.clearAll()
        val id = SabrPlaybackRegistry.register(metadata())
        val taken = SabrPlaybackRegistry.take(id)
        assertNotNull(taken)
        assertNull(SabrPlaybackRegistry.take(id))
        assertTrue(requireNotNull(taken).hasProofToken())
        taken?.clearProofToken()
    }

    @Test fun discardClearsPendingToken() {
        SabrPlaybackRegistry.clearAll()
        val value = metadata()
        val id = SabrPlaybackRegistry.register(value)
        SabrPlaybackRegistry.discard(id)
        assertFalse(value.hasProofToken())
        assertNull(SabrPlaybackRegistry.take(id))
    }

    @Test fun capacityOverflowClearsRejectedMetadata() {
        SabrPlaybackRegistry.clearAll()
        repeat(8) { SabrPlaybackRegistry.register(metadata()) }
        val rejected = metadata()
        val failure = runCatching { SabrPlaybackRegistry.register(rejected) }.exceptionOrNull()
        assertTrue(failure is IllegalStateException)
        assertFalse(rejected.hasProofToken())
        SabrPlaybackRegistry.clearAll()
    }

    @Test fun vidxlyCleanupDoesNotWipeSwarlyxHandoffs() {
        SabrPlaybackRegistry.clearAll()
        SabrPlaybackRegistry.clearSwarlyx()
        val vidxly = metadata()
        val swarlyx = metadata()
        SabrPlaybackRegistry.register(vidxly)
        SabrPlaybackRegistry.registerSwarlyx(swarlyx)
        SabrPlaybackRegistry.clearAll()
        assertFalse(vidxly.hasProofToken())
        assertTrue(swarlyx.hasProofToken())
        SabrPlaybackRegistry.clearSwarlyx()
        assertFalse(swarlyx.hasProofToken())
    }

    @Test fun clearAllWipesPendingTokens() {
        SabrPlaybackRegistry.clearAll()
        val pending = List(3) { metadata() }
        pending.forEach { SabrPlaybackRegistry.register(it) }
        SabrPlaybackRegistry.clearAll()
        assertTrue(pending.none { it.hasProofToken() })
    }
}
