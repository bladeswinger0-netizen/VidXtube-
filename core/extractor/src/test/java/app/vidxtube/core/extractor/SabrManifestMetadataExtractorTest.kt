package app.vidxtube.core.extractor

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SabrManifestMetadataExtractorTest {
    @Test
    fun acceptsOnlyHttpsGoogleVideoManifestHosts() {
        val extractor = SabrManifestMetadataExtractor()
        assertTrue(extractor.isTrustedManifestUrl("https://manifest.googlevideo.com/api/manifest/dash"))
        assert(extractor.isTrustedManifestUrl("https://rr1.googlevideo.com/videoplayback"))
        assert(extractor.isTrustedManifestUrl("https://googlevideo.com/manifest.mpd"))
        assertFalse(extractor.isTrustedManifestUrl("http://manifest.googlevideo.com/manifest.mpd"))
        assert(!extractor.isTrustedManifestUrl("https://googlevideo.com.attacker.example/manifest.mpd"))
        assert(!extractor.isTrustedManifestUrl("https://attacker-googlevideo.com/manifest.mpd"))
        assert(!extractor.isTrustedManifestUrl("https://attacker.example/manifest.mpd"))
        assert(!extractor.isTrustedManifestUrl("https://rr1.googlevideo.com:8443/manifest.mpd"))
        assert(!extractor.isTrustedManifestUrl("https://user:pass@rr1.googlevideo.com/manifest.mpd"))
        assert(!extractor.isTrustedManifestUrl("https://rr1.googlevideo.com/manifest.mpd#fragment"))
        assert(!extractor.isTrustedManifestUrl("not a url"))
    }

    @Test
    fun rejectsUntrustedManifestUrlsWithoutNetwork() {
        val extractor = SabrManifestMetadataExtractor()
        assertNull(extractor.extract("http://example.invalid/manifest.mpd"))
        assertNull(extractor.extract("file:///tmp/manifest.mpd"))
        assertNull(extractor.extract("https://attacker.example/manifest.mpd"))
        assertNull(extractor.extract("not a url"))
    }
}
