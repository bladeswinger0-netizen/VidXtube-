package app.vidxtube.core.sabr.session

import app.vidxtube.core.sabr.protocol.SabrContextSendingPolicyMetadata
import app.vidxtube.core.sabr.protocol.SabrContextUpdate
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SabrSessionContextStoreTest {
    @Test fun retainsOpaqueContextAndHonorsSendByDefault() {
        val store = SabrSessionContextStore()
        assertTrue(store.accept(SabrContextUpdate(type = 4, scope = 1, value = byteArrayOf(9, 8), sendByDefault = true)))
        val snapshot = store.snapshotForRequest()
        assertEquals(listOf(4), snapshot.contextsToSend.map { it.type })
        assertArrayEquals(byteArrayOf(9, 8), snapshot.contextsToSend.single().value)
        assertTrue(snapshot.unsentContextTypes.isEmpty())
    }

    @Test fun keepExistingPreventsOverwriteAndOverwriteReplacesValue() {
        val store = SabrSessionContextStore()
        store.accept(SabrContextUpdate(type = 1, value = byteArrayOf(1), sendByDefault = true))
        assertFalse(store.accept(SabrContextUpdate(type = 1, value = byteArrayOf(2), writePolicy = 2)))
        assertArrayEquals(byteArrayOf(1), store.snapshotForRequest().contextsToSend.single().value)
        assertTrue(store.accept(SabrContextUpdate(type = 1, value = byteArrayOf(3), writePolicy = 1)))
        assertArrayEquals(byteArrayOf(3), store.snapshotForRequest().contextsToSend.single().value)
    }

    @Test fun appliesStartStopAndDiscardPolicyInDefinedOrder() {
        val store = SabrSessionContextStore()
        store.accept(SabrContextUpdate(type = 1, value = byteArrayOf(1)))
        store.accept(SabrContextUpdate(type = 2, value = byteArrayOf(2), sendByDefault = true))
        store.apply(SabrContextSendingPolicyMetadata(
            startPolicy = listOf(1),
            stopPolicy = listOf(2),
            discardPolicy = listOf(2)
        ))
        val snapshot = store.snapshotForRequest()
        assertEquals(listOf(1), snapshot.contextsToSend.map { it.type })
        assertTrue(snapshot.unsentContextTypes.isEmpty())
        assertEquals(1, store.contextTypeCount())
        assertEquals(1, store.totalValueByteCount())
    }

    @Test fun discardRemovesValueButDoesNotImplicitlyClearActiveTypeMarker() {
        val store = SabrSessionContextStore()
        store.accept(SabrContextUpdate(type = 8, value = byteArrayOf(1), sendByDefault = true))
        store.apply(SabrContextSendingPolicyMetadata(
            startPolicy = emptyList(),
            stopPolicy = emptyList(),
            discardPolicy = listOf(8)
        ))
        assertEquals(0, store.contextTypeCount())
        // Match upstream SabrStream: discard deletes the value, not the active-type set.
        store.accept(SabrContextUpdate(type = 8, value = byteArrayOf(2)))
        assertEquals(listOf(8), store.snapshotForRequest().contextsToSend.map { it.type })
    }

    @Test fun snapshotsAreDefensiveAndClearResetsState() {
        val store = SabrSessionContextStore()
        store.accept(SabrContextUpdate(type = 7, value = byteArrayOf(4), sendByDefault = true))
        val first = store.snapshotForRequest()
        first.contextsToSend.single().value[0] = 99
        assertArrayEquals(byteArrayOf(4), store.snapshotForRequest().contextsToSend.single().value)
        store.clear()
        assertEquals(0, store.contextTypeCount())
        assertEquals(0, store.totalValueByteCount())
        assertTrue(store.snapshotForRequest().contextsToSend.isEmpty())
    }

    @Test fun enforcesTypeAndAggregateLimits() {
        val store = SabrSessionContextStore(maxContextTypes = 1, maxValueBytes = 3, maxTotalValueBytes = 3)
        store.accept(SabrContextUpdate(type = 1, value = byteArrayOf(1, 2)))
        assertThrows(IllegalArgumentException::class.java) {
            store.accept(SabrContextUpdate(type = 2, value = byteArrayOf(3)))
        }
        assertThrows(IllegalArgumentException::class.java) {
            store.accept(SabrContextUpdate(type = 1, value = byteArrayOf(1, 2, 3, 4)))
        }
        assertThrows(IllegalArgumentException::class.java) {
            store.accept(SabrContextUpdate(type = 1, value = byteArrayOf(1, 2), writePolicy = 99))
        }
    }

    @Test fun incompleteAndEmptyUpdatesAreIgnored() {
        val store = SabrSessionContextStore()
        assertFalse(store.accept(SabrContextUpdate(type = null, value = byteArrayOf(1))))
        assertFalse(store.accept(SabrContextUpdate(type = 1, value = byteArrayOf())))
        assertEquals(0, store.contextTypeCount())
    }
}
