package app.vidxtube.core.extractor

import org.junit.Assert.assertNull
import org.junit.Test

class SabrManifestMetadataExtractorTest {
    @Test
    fun rejectsNonHttpsAndMalformedManifestUrlsWithoutNetwork() {
        val extractor = SabrManifestMetadataExtractor()
        assertNull(extractor.extract("http://example.invalid/manifest.mpd"))
        assertNull(extractor.extract("file:///tmp/manifest.mpd"))
        assertNull(extractor.extract("https://user:pass@example.invalid/manifest.mpd"))
        assertNull(extractor.extract("not a url"))
    }
}
