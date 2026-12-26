package app.vidxtube.core.player

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackUrlPolicyTest {
    @Test fun acceptsWellFormedHttpsCaptionUrls() {
        assertTrue(PlaybackUrlPolicy.isSecureHttpsUrl("https://www.youtube.com/api/timedtext?v=abcdefghijk"))
        assertTrue(PlaybackUrlPolicy.isSecureHttpsUrl("https://www.googlevideo.com/caption?x=1"))
    }

    @Test fun rejectsHttpMalformedAndCredentialBearingUrls() {
        assertFalse(PlaybackUrlPolicy.isSecureHttpsUrl("http://www.youtube.com/api/timedtext"))
        assertFalse(PlaybackUrlPolicy.isSecureHttpsUrl("https://user:password@example.com/captions"))
        assertFalse(PlaybackUrlPolicy.isSecureHttpsUrl("https://"))
        assertFalse(PlaybackUrlPolicy.isSecureHttpsUrl("not a url"))
        assertFalse(PlaybackUrlPolicy.isSecureHttpsUrl(null))
    }

    @Test fun rejectsLocalHostnamesAndInvalidPorts() {
        assertFalse(PlaybackUrlPolicy.isSecureHttpsUrl("https://localhost/captions"))
        assertFalse(PlaybackUrlPolicy.isSecureHttpsUrl("https://captions.local/captions"))
        assertFalse(PlaybackUrlPolicy.isSecureHttpsUrl("https://example.com:70000/captions"))
    }
}
