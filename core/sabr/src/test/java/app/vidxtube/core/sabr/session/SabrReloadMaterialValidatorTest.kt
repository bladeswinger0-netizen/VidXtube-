package app.vidxtube.core.sabr.session

import app.vidxtube.core.model.SabrPlaybackFormat
import app.vidxtube.core.model.SabrPlaybackMetadata
import org.junit.Assert.assertThrows
import org.junit.Test

class SabrReloadMaterialValidatorTest {
    private fun material(
        videoId: String = "abcdefghijk",
        endpoint: String = "https://rr1.googlevideo.com/videoplayback",
        audioItag: Int = 140,
        videoItag: Int? = 137,
        config: String? = "AQID"
    ) = SabrReloadMaterial(
        videoId = videoId,
        metadata = SabrPlaybackMetadata(
            endpoint = endpoint,
            encodedStreamerConfig = config,
            formats = listOf(
                SabrPlaybackFormat(140, "audio/mp4", "mp4a.40.2", null, null, 128000, "default", "English", false),
                SabrPlaybackFormat(137, "video/mp4", "avc1.640028", 1920, 1080, 4_000_000, null, null, false)
            ),
            requiresProofOfOriginToken = false
        ),
        audioItag = audioItag,
        videoItag = videoItag
    )

    @Test fun acceptsValidRefreshedMetadata() {
        SabrReloadMaterialValidator.validate(material(), "abcdefghijk")
    }

    @Test fun rejectsCrossVideoAndMalformedVideoIdentity() {
        assertThrows(SabrSessionUnavailableException::class.java) {
            SabrReloadMaterialValidator.validate(material(videoId = "lmnopqrstuv"), "abcdefghijk")
        }
        assertThrows(SabrSessionUnavailableException::class.java) {
            SabrReloadMaterialValidator.validate(material(videoId = "short"), "abcdefghijk")
        }
        assertThrows(SabrSessionUnavailableException::class.java) {
            SabrReloadMaterialValidator.validate(material(), "invalid")
        }
    }

    @Test fun rejectsNonHttpsAndUntrustedEndpointHosts() {
        assertThrows(SabrSessionUnavailableException::class.java) {
            SabrReloadMaterialValidator.validate(material(endpoint = "http://rr1.googlevideo.com/videoplayback"), "abcdefghijk")
        }
        assertThrows(SabrSessionUnavailableException::class.java) {
            SabrReloadMaterialValidator.validate(material(endpoint = "https://attacker.example/videoplayback"), "abcdefghijk")
        }
    }

    @Test fun rejectsEndpointUserInfoAndFragments() {
        assertThrows(SabrSessionUnavailableException::class.java) {
            SabrReloadMaterialValidator.validate(material(endpoint = "https://user@rr1.googlevideo.com/videoplayback"), "abcdefghijk")
        }
        assertThrows(SabrSessionUnavailableException::class.java) {
            SabrReloadMaterialValidator.validate(material(endpoint = "https://rr1.googlevideo.com/videoplayback#fragment"), "abcdefghijk")
        }
    }

    @Test fun rejectsMissingOrWrongSelectedFormats() {
        assertThrows(SabrSessionUnavailableException::class.java) {
            SabrReloadMaterialValidator.validate(material(audioItag = 137), "abcdefghijk")
        }
        assertThrows(SabrSessionUnavailableException::class.java) {
            SabrReloadMaterialValidator.validate(material(videoItag = 140), "abcdefghijk")
        }
        assertThrows(SabrSessionUnavailableException::class.java) {
            SabrReloadMaterialValidator.validate(material(videoItag = 140, audioItag = 140), "abcdefghijk")
        }
    }

    @Test fun rejectsMalformedAndOversizedStreamerConfig() {
        assertThrows(SabrSessionUnavailableException::class.java) {
            SabrReloadMaterialValidator.validate(material(config = "not-base64!"), "abcdefghijk")
        }
        assertThrows(SabrSessionUnavailableException::class.java) {
            SabrReloadMaterialValidator.validate(material(config = "A".repeat(512 * 1024 + 1)), "abcdefghijk")
        }
    }
}
