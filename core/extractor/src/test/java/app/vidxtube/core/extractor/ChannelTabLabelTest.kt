package app.vidxtube.core.extractor

import org.junit.Assert.assertEquals
import org.junit.Test

class ChannelTabLabelTest {
    @Test
    fun mapsYouTubeChannelTabsToReadableLabels() {
        assertEquals("Home", channelTabLabel("home"))
        assertEquals("Videos", channelTabLabel("videos"))
        assertEquals("Shorts", channelTabLabel("shorts"))
        assertEquals("Live", channelTabLabel("streams"))
        assertEquals("Playlists", channelTabLabel("playlists"))
        assertEquals("Community", channelTabLabel("community"))
        assertEquals("About", channelTabLabel("about"))
    }

    @Test
    fun normalizesUnknownTabLabelsWithoutLosingTheirMeaning() {
        assertEquals("Podcasts", channelTabLabel("podcasts"))
        assertEquals("Featured videos", channelTabLabel("featured-videos"))
        assertEquals("Live", channelTabLabel(" LIVE "))
    }
}
