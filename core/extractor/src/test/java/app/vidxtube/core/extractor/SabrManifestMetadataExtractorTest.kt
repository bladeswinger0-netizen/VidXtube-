package app.vidxtube.core.extractor

import app.vidxtube.core.sabr.protocol.SabrFormatId
import app.vidxtube.core.sabr.manifest.SabrManifestFormat
import org.junit.Assert.assertEquals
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

    @Test
    fun mapsFormatIdentityRangesAndTimingIntoPlaybackModel() {
        val source = SabrManifestFormat(
            formatId = SabrFormatId(137, 123456L, "itag=137"),
            mimeType = "video/mp4",
            codecs = "avc1.640028",
            width = 1920,
            height = 1080,
            bitrate = 4_000_000,
            quality = "hd1080",
            qualityLabel = "1080p",
            audioTrackId = null,
            language = null,
            audioChannels = null,
            sampleRate = null,
            durationMs = 91_000L,
            initRangeStart = 0L,
            initRangeEnd = 699L,
            indexRangeStart = 700L,
            indexRangeEnd = 899L,
            isDrc = false
        )
        val mapped = source.toPlaybackFormat()!!
        assertEquals(137, mapped.itag)
        assertEquals(123456L, mapped.lastModified)
        assertEquals("itag=137", mapped.xtags)
        assertEquals("1080p", mapped.qualityLabel)
        assertEquals(91_000L, mapped.durationMs)
        assertEquals(0L, mapped.initializationRange?.start)
        assertEquals(699L, mapped.initializationRange?.end)
        assertEquals(700L, mapped.indexRange?.start)
        assertEquals(899L, mapped.indexRange?.end)
    }

    @Test
    fun ignoresMalformedOrIncompleteByteRangesAndInvalidItags() {
        val source = SabrManifestFormat(
            formatId = SabrFormatId(137),
            mimeType = "video/mp4",
            codecs = null,
            width = 1920,
            height = 1080,
            bitrate = null,
            quality = null,
            qualityLabel = null,
            audioTrackId = null,
            language = null,
            audioChannels = null,
            sampleRate = null,
            durationMs = null,
            initRangeStart = 10L,
            initRangeEnd = 2L,
            indexRangeStart = 20L,
            indexRangeEnd = null,
            isDrc = false
        )
        val mapped = source.toPlaybackFormat()!!
        assertNull(mapped.initializationRange)
        assertNull(mapped.indexRange)
        assertNull(source.copy(formatId = SabrFormatId(0)).toPlaybackFormat())
    }
}
