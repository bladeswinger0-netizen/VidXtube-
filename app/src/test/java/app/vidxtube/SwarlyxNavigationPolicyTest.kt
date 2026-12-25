package app.vidxtube

import org.junit.Assert.assertEquals
import org.junit.Test

class SwarlyxNavigationPolicyTest {
    @Test fun selectingTopLevelDestinationCreatesTypedRouteStack() {
        assertEquals(listOf(SwarlyxRoute.DISCOVER, SwarlyxRoute.LIBRARY),
            SwarlyxNavigationPolicy.navigate(SwarlyxRoute.LIBRARY))
        assertEquals(listOf(SwarlyxRoute.DISCOVER, SwarlyxRoute.QUEUE),
            SwarlyxNavigationPolicy.navigate(SwarlyxRoute.QUEUE))
    }

    @Test fun selectingDiscoverResetsTheStack() {
        assertEquals(listOf(SwarlyxRoute.DISCOVER),
            SwarlyxNavigationPolicy.navigate(SwarlyxRoute.DISCOVER))
    }

    @Test fun backReturnsToDiscoverAndNeverCreatesAnEmptyStack() {
        assertEquals(listOf(SwarlyxRoute.DISCOVER),
            SwarlyxNavigationPolicy.back(listOf(SwarlyxRoute.DISCOVER, SwarlyxRoute.PLAYLISTS)))
        assertEquals(listOf(SwarlyxRoute.DISCOVER),
            SwarlyxNavigationPolicy.back(emptyList()))
    }
}
