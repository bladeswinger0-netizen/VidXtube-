package app.vidxtube.core.sabr.manifest

import java.util.Base64
import org.junit.Assert.*
import org.junit.Test

class SabrManifestParserTest {
    private fun manifest(payload: String, extras: String = ""): String {
        val encoded = Base64.getEncoder().encodeToString(payload.toByteArray())
        return """<MPD xmlns="urn:mpeg:dash:schema:mpd:2011" type="static" mediaPresentationDuration="PT2M"><SupplementalProperty schemeIdUri="urn:youtube:sabr" value="$encoded"/>$extras</MPD>"""
    }
    @Test fun parsesFormatsAndRedactsEphemeralSecrets() {
        val json = """{"serverAbrStreamingUrl":"https://sabr.example.test/videoplayback?sig=secret","ustreamerConfig":"config","poToken":"private-token","adaptiveFormats":[{"itag":137,"mimeType":"video/mp4","width":1920,"height":1080,"bitrate":3000000,"lastModified":"12345"},{"itag":140,"mimeType":"audio/mp4","audioChannels":2,"language":"en"}]}"""
        val parsed = SabrManifestParser.parse(manifest(json, "<BaseURL>sabr://video?key=137:</BaseURL><BaseURL>sabr://audio?key=140:</BaseURL>"))
        assertTrue(parsed.isSabr); assertEquals(120000L, parsed.durationMs); assertEquals(2, parsed.formats.size)
        assertEquals(137, parsed.formats.first { it.isVideo }.formatId.itag)
        assertEquals("en", parsed.formats.first { it.isAudio }.language)
        assertTrue(parsed.hasProofOfOriginToken); assertTrue(parsed.toString().contains("[REDACTED]"))
        assertFalse(parsed.toString().contains("private-token"))
        assertEquals("https", java.net.URI(parsed.endpointForTransport()).scheme)
        assertEquals(2, parsed.baseUrls.size)
    }
    @Test fun rejectsUnsafeEndpointAndIgnoresNonSabrBaseUrls() {
        val json = """{"serverAbrStreamingUrl":"http://user:pass@example.test/x","adaptiveFormats":[{"itag":137,"mimeType":"video/mp4"}]}"""
        val parsed = SabrManifestParser.parse(manifest(json, "<BaseURL>https://example.test/file.mp4</BaseURL><BaseURL>sabr://evil.example/x</BaseURL>"))
        assertNull(parsed.endpointForTransport()); assertTrue(parsed.baseUrls.isEmpty())
        assertTrue(parsed.warnings.any { it.contains("rejected") })
    }
    @Test fun rejectsDoctypeAndOversizedInput() {
        assertThrows(IllegalArgumentException::class.java) { SabrManifestParser.parse("""<!DOCTYPE x [<!ENTITY e SYSTEM "file:///etc/passwd">]><MPD>&e;</MPD>""") }
        assertThrows(IllegalArgumentException::class.java) { SabrManifestParser.parse("x".repeat(2 * 1024 * 1024 + 1)) }
    }
    @Test fun malformedSupplementalPayloadProducesNonSabrDescriptor() {
        val parsed = SabrManifestParser.parse("""<MPD><SupplementalProperty schemeIdUri="urn:youtube:sabr" value="%%%"/></MPD>""")
        assertFalse(parsed.isSabr); assertTrue(parsed.warnings.isNotEmpty())
    }
}
