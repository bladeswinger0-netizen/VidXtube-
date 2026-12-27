package app.vidxtube.core.sabr.session

import app.vidxtube.core.sabr.protocol.NextRequestPolicyMetadata
import app.vidxtube.core.sabr.protocol.RequestCancellationPolicyItem
import app.vidxtube.core.sabr.protocol.RequestCancellationPolicyMetadata
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class SabrSessionPolicyStoreTest {
    @Test fun retainsSafeSchedulingFieldsAndDropsPlaybackCookie() {
        val store = SabrSessionPolicyStore()
        store.acceptNextRequestPolicy(NextRequestPolicyMetadata(
            targetAudioReadaheadMs = 12_000, targetVideoReadaheadMs = 18_000,
            backoffTimeMs = 500, playbackCookie = byteArrayOf(1, 2, 3),
            videoId = "video-123", sendInitialSabrRequest = true
        ))
        val snapshot = store.snapshot().nextRequest!!
        assertEquals(12_000, snapshot.targetAudioReadaheadMs)
        assertEquals(18_000, snapshot.targetVideoReadaheadMs)
        assertEquals(500, snapshot.backoffTimeMs)
        assertEquals("video-123", snapshot.videoId)
        assertEquals(true, snapshot.sendInitialSabrRequest)
    }

    @Test fun retainsCancellationThresholdsAsPassiveMetadata() {
        val store = SabrSessionPolicyStore()
        store.acceptCancellationPolicy(RequestCancellationPolicyMetadata(
            policyEnforcementIntervalMs = 1_000,
            items = listOf(RequestCancellationPolicyItem(unknownField1 = 7, minReadaheadMs = 2_000)),
            noDataTimeoutMs = 8_000
        ))
        val snapshot = store.snapshot().cancellation!!
        assertEquals(1_000, snapshot.policyEnforcementIntervalMs)
        assertEquals(7, snapshot.items.single().unknownField1)
        assertEquals(2_000, snapshot.items.single().minReadaheadMs)
        assertEquals(8_000, snapshot.noDataTimeoutMs)
    }

    @Test fun rejectsInvalidDirectMetadataAndClearsSessionState() {
        val store = SabrSessionPolicyStore()
        assertThrows(IllegalArgumentException::class.java) {
            store.acceptNextRequestPolicy(NextRequestPolicyMetadata(backoffTimeMs = -1))
        }
        assertThrows(IllegalArgumentException::class.java) {
            store.acceptCancellationPolicy(RequestCancellationPolicyMetadata(noDataTimeoutMs = -1))
        }
        store.acceptNextRequestPolicy(NextRequestPolicyMetadata(videoId = "v"))
        store.acceptCancellationPolicy(RequestCancellationPolicyMetadata())
        store.clear()
        assertNull(store.snapshot().nextRequest)
        assertNull(store.snapshot().cancellation)
    }
}
