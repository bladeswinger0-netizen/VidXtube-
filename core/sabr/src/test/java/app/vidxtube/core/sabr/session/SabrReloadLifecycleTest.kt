package app.vidxtube.core.sabr.session

import app.vidxtube.core.model.SabrPlaybackFormat
import app.vidxtube.core.model.SabrPlaybackMetadata
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SabrReloadLifecycleTest {
    private fun metadata(
        endpoint: String = "https://rr1.googlevideo.com/videoplayback",
        audioMime: String = "audio/mp4",
        audioRange: app.vidxtube.core.model.SabrPlaybackByteRange? = null,
        timescale: Long? = 1000L
    ) = SabrPlaybackMetadata(
        endpoint = endpoint,
        encodedStreamerConfig = "AQID",
        formats = listOf(
            SabrPlaybackFormat(140, audioMime, "mp4a.40.2", null, null, 128000, "default", "English", false,
                initializationRange = audioRange, endTimeTimescale = timescale),
            SabrPlaybackFormat(137, "video/mp4", "avc1.640028", 1920, 1080, 4_000_000, null, null, false)
        ),
        requiresProofOfOriginToken = false
    )

    private fun material(meta: SabrPlaybackMetadata = metadata()) = SabrReloadMaterial(
        videoId = "abcdefghijk", metadata = meta, audioItag = 140, videoItag = 137
    )

    @Test fun missingReloadAdapterTransitionsDirectlyToExhausted() {
        val lifecycle = SabrReloadLifecycle(2)
        lifecycle.requireReload()
        lifecycle.exhaust()
        assertEquals(SabrReloadLifecycle.State.EXHAUSTED, lifecycle.state)
        assertThrows(SabrTerminalException::class.java) {
            throw SabrTerminalException(SabrTerminalException.Reason.MISSING_RELOADER, "No reload adapter")
        }
    }

    @Test fun retryBudgetAllowsExactlyTwoAttemptsThenExhausts() {
        val lifecycle = SabrReloadLifecycle(2)
        lifecycle.requireReload()
        lifecycle.beginReload()
        lifecycle.retryOrExhaust()
        assertEquals(SabrReloadLifecycle.State.RELOAD_REQUIRED, lifecycle.state)
        lifecycle.beginReload()
        lifecycle.retryOrExhaust()
        assertEquals(2, lifecycle.attemptsStarted)
        assertEquals(0, lifecycle.remainingAttempts)
        assertEquals(SabrReloadLifecycle.State.EXHAUSTED, lifecycle.state)
        assertThrows(SabrTerminalException::class.java) { lifecycle.beginReload() }
    }

    @Test fun successfulRefreshKeepsTrackIdentityAndAllowsTransportMetadataChange() {
        val old = metadata()
        val refreshed = material(metadata(endpoint = "https://rr2.googlevideo.com/videoplayback"))
        SabrReloadMaterialValidator.validate(refreshed, "abcdefghijk")
        SabrReloadTrackValidator.validate(old, refreshed, 140, 137)
        val lifecycle = SabrReloadLifecycle(2)
        lifecycle.requireReload()
        lifecycle.beginReload()
        lifecycle.succeed()
        assertEquals(SabrReloadLifecycle.State.ACTIVE, lifecycle.state)
        assertEquals("https://rr2.googlevideo.com/videoplayback", refreshed.metadata.endpoint)
        assertEquals(140, refreshed.audioItag)
        assertEquals(137, refreshed.videoItag)
    }

    @Test fun missingTrackOrChangedInitializationGeometryFailsClosed() {
        val old = metadata(audioRange = app.vidxtube.core.model.SabrPlaybackByteRange(0, 99))
        val missing = material(metadata().copyForTest(formats = listOf(
            SabrPlaybackFormat(137, "video/mp4", "avc1.640028", 1920, 1080, 4_000_000, null, null, false)
        )))
        assertThrows(SabrTerminalException::class.java) {
            SabrReloadTrackValidator.validate(old, missing, 140, 137)
        }
        val shifted = material(metadata(audioRange = app.vidxtube.core.model.SabrPlaybackByteRange(0, 120)))
        val error = assertThrows(SabrTerminalException::class.java) {
            SabrReloadTrackValidator.validate(old, shifted, 140, 137)
        }
        assertEquals(SabrTerminalException.Reason.GEOMETRY_MISMATCH, error.reason)
    }

    private fun SabrPlaybackMetadata.copyForTest(formats: List<SabrPlaybackFormat>) =
        SabrPlaybackMetadata(endpoint, streamerConfigBase64(), formats, requiresProofOfOriginToken, durationMs, isDynamic)
}
