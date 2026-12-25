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

    @Test fun nestedDestinationsPushAndBackRestoresExactParent() {
        val playlists = SwarlyxNavigationPolicy.navigate(SwarlyxRoute.PLAYLISTS)
        val detail = SwarlyxNavigationPolicy.push(playlists, SwarlyxRoute.PLAYLIST_DETAIL)
        val nowPlaying = SwarlyxNavigationPolicy.push(detail, SwarlyxRoute.NOW_PLAYING)
        assertEquals(listOf(SwarlyxRoute.DISCOVER, SwarlyxRoute.PLAYLISTS,
            SwarlyxRoute.PLAYLIST_DETAIL, SwarlyxRoute.NOW_PLAYING), nowPlaying)
        assertEquals(detail, SwarlyxNavigationPolicy.back(nowPlaying))
        assertEquals(playlists, SwarlyxNavigationPolicy.back(detail))
    }

    @Test fun sectionRemainsStableWhileNestedDestinationsAreOpen() {
        val stack = listOf(SwarlyxRoute.DISCOVER, SwarlyxRoute.LIBRARY,
            SwarlyxRoute.NOW_PLAYING, SwarlyxRoute.IMMERSIVE_LYRICS)
        assertEquals(SwarlyxRoute.LIBRARY, SwarlyxNavigationPolicy.section(stack))
    }

    @Test fun pushDoesNotDuplicateTheCurrentDestination() {
        val stack = listOf(SwarlyxRoute.DISCOVER, SwarlyxRoute.ARTIST_DETAIL)
        assertEquals(stack, SwarlyxNavigationPolicy.push(stack, SwarlyxRoute.ARTIST_DETAIL))
    }

    @Test fun backNeverCreatesAnEmptyStack() {
        assertEquals(listOf(SwarlyxRoute.DISCOVER),
            SwarlyxNavigationPolicy.back(emptyList()))
        assertEquals(listOf(SwarlyxRoute.DISCOVER),
            SwarlyxNavigationPolicy.back(listOf(SwarlyxRoute.DISCOVER)))
    }
}
