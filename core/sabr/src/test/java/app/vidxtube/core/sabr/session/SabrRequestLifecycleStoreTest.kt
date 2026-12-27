package app.vidxtube.core.sabr.session

import app.vidxtube.core.sabr.protocol.RequestIdentifierMetadata
import app.vidxtube.core.sabr.protocol.SabrRedirectMetadata
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Test

class SabrRequestLifecycleStoreTest {
    @Test fun retainsOnlyRequestIdentifierPresenceAndLength() {
        val store = SabrRequestLifecycleStore()
        store.acceptRequestIdentifier(RequestIdentifierMetadata("opaque-secret"))
        val snapshot = store.snapshot()
        assertTrue(snapshot.hasRequestIdentifier)
        assertEquals(13, snapshot.requestIdentifierUtf8Bytes)
        // Snapshot has no field containing the original token.
        assertNull(snapshot.redirect)
    }

    @Test fun emptyIdentifierClearsPresenceWithoutRetainingToken() {
        val store = SabrRequestLifecycleStore()
        store.acceptRequestIdentifier(RequestIdentifierMetadata("token"))
        store.acceptRequestIdentifier(RequestIdentifierMetadata(""))
        assertFalse(store.snapshot().hasRequestIdentifier)
        assertNull(store.snapshot().requestIdentifierUtf8Bytes)
    }

    @Test fun classifiesSameOriginWithoutFollowingRedirect() {
        val store = SabrRequestLifecycleStore()
        store.acceptRedirect(
            SabrRedirectMetadata("https://EXAMPLE.com:443/new/path?signature=secret#fragment"),
            "https://example.com/old"
        )
        val redirect = store.snapshot().redirect!!
        assertEquals("example.com", redirect.host)
        assertEquals(443, redirect.port)
        assertEquals(SabrRequestLifecycleStore.RedirectReview.SAME_ORIGIN_REVIEW_REQUIRED, redirect.review)
    }

    @Test fun allowlistedAndUntrustedHostsRemainReviewOnly() {
        val store = SabrRequestLifecycleStore()
        store.acceptRedirect(SabrRedirectMetadata("https://media.example.net/stream"), "https://example.com", setOf("MEDIA.EXAMPLE.NET"))
        assertEquals(
            SabrRequestLifecycleStore.RedirectReview.ALLOWLISTED_HOST_REVIEW_REQUIRED,
            store.snapshot().redirect!!.review
        )
        store.acceptRedirect(SabrRedirectMetadata("https://other.example.org/stream"), "https://example.com")
        assertEquals(
            SabrRequestLifecycleStore.RedirectReview.EXPLICIT_AUTHORIZATION_REQUIRED,
            store.snapshot().redirect!!.review
        )
    }

    @Test fun rejectsInvalidCurrentOrTargetUrlAndNeverAcceptsUserInfo() {
        val store = SabrRequestLifecycleStore()
        assertThrows(IllegalArgumentException::class.java) {
            store.acceptRedirect(SabrRedirectMetadata("file:///etc/passwd"), "https://example.com")
        }
        assertThrows(IllegalArgumentException::class.java) {
            store.acceptRedirect(SabrRedirectMetadata("https://user:pass@example.com/path"), "https://example.com")
        }
    }

    @Test fun clearDropsAllLifecycleMetadata() {
        val store = SabrRequestLifecycleStore()
        store.acceptRequestIdentifier(RequestIdentifierMetadata("token"))
        store.acceptRedirect(SabrRedirectMetadata("https://example.net/a?x=y"), "https://example.com")
        store.clear()
        val snapshot = store.snapshot()
        assertFalse(snapshot.hasRequestIdentifier)
        assertNull(snapshot.requestIdentifierUtf8Bytes)
        assertNull(snapshot.redirect)
    }
}
