package app.vidxtube.core.extractor

import app.vidxtube.core.model.ResolveOutcome
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoExtractionRepositoryTest {
    private class FakeProvider(
        override val id: String,
        private val result: ResolveOutcome
    ) : ExtractionProvider {
        var calls = 0
        override suspend fun resolve(url: String): ResolveOutcome {
            calls++
            return result
        }
    }

    @Test
    fun nonRetryableFailureDoesNotCallFallback() = runBlocking {
        val primary = FakeProvider("primary", ResolveOutcome.Failed("blocked", false))
        val fallback = FakeProvider("fallback", ResolveOutcome.Failed("unused", false))
        val result = VideoExtractionRepository(primary, fallback).resolve("https://example.test/watch")
        assertEquals("blocked", (result as ResolveOutcome.Failed).message)
        assertEquals(1, primary.calls)
        assertEquals(0, fallback.calls)
    }

    @Test
    fun accessDeniedAndRateLimitedFailuresDoNotImmediatelyFanOutToFallback() = runBlocking {
        listOf("HTTP 403 Forbidden", "HTTP 429 Too Many Requests").forEach { failure ->
            val primary = FakeProvider("newpipe", ResolveOutcome.Failed(failure, true))
            val fallback = FakeProvider("yt-dlp", ResolveOutcome.Failed("must not run", false))
            val result = VideoExtractionRepository(primary, fallback).resolve(
                "https://www.youtube.com/watch?v=abcdefghijk"
            )
            assertTrue(result is ResolveOutcome.Failed)
            assertEquals(1, primary.calls)
            assertEquals(0, fallback.calls)
        }
    }

    @Test
    fun retryableFailureUsesConfiguredFallback() = runBlocking {
        val primary = FakeProvider("primary", ResolveOutcome.Failed("temporary network failure", true))
        val fallback = FakeProvider("fallback", ResolveOutcome.Failed("fallback unavailable", false))
        val result = VideoExtractionRepository(primary, fallback).resolve("https://example.test/watch")
        assertTrue((result as ResolveOutcome.Failed).message.contains("fallback unavailable"))
        assertEquals(1, primary.calls)
        assertEquals(1, fallback.calls)
    }

    @Test
    fun retryableFailureReturnsFallbackSuccess() = runBlocking {
        val video = app.vidxtube.core.model.Video("id", "title", null, null, null, null, url = "https://example.test/watch")
        val primary = FakeProvider("primary", ResolveOutcome.Failed("temporary network failure", true))
        val fallback = FakeProvider("fallback", ResolveOutcome.Resolved(
            video, listOf(app.vidxtube.core.model.StreamVariant("https://cdn.test/v", "video/mp4", 1080, 1_000_000, false)), "yt-dlp"
        ))
        val result = VideoExtractionRepository(primary, fallback).resolve(video.url)
        assertTrue(result is ResolveOutcome.Resolved)
        assertEquals(1, fallback.calls)
    }


    @Test
    fun audioOnlyResolutionUsesFallbackWhenPrimarySucceedsWithoutAudioFormats() = runBlocking {
        val video = app.vidxtube.core.model.Video(
            "id", "title", null, null, null, null,
            url = "https://www.youtube.com/watch?v=abcdefghijk"
        )
        val primary = FakeProvider("newpipe", ResolveOutcome.Resolved(
            video,
            listOf(app.vidxtube.core.model.StreamVariant(
                "https://cdn.test/video.mp4", "video/mp4", 720, 1_000_000L, false
            )),
            "newpipe"
        ))
        val fallback = FakeProvider("yt-dlp", ResolveOutcome.Resolved(
            video,
            listOf(app.vidxtube.core.model.StreamVariant(
                "https://cdn.test/audio.m4a", "audio/mp4", null, 128_000L, true
            )),
            "yt-dlp"
        ))

        val result = VideoExtractionRepository(primary, fallback).resolveAudioOnly(video.url)

        assertTrue(result is ResolveOutcome.Resolved)
        assertTrue((result as ResolveOutcome.Resolved).streams.any { it.isAudioOnly })
        assertEquals(1, primary.calls)
        assertEquals(1, fallback.calls)
    }

    @Test
    fun audioOnlyAnonymousAccessChallengeDoesNotCallFallback() = runBlocking {
        val primary = FakeProvider("newpipe", ResolveOutcome.Failed(
            "LOGIN_REQUIRED: Sign in to confirm that you're not a bot", true
        ))
        val fallback = FakeProvider("yt-dlp", ResolveOutcome.Failed("must not run", false))
        val result = VideoExtractionRepository(primary, fallback).resolveAudioOnly(
            "https://www.youtube.com/watch?v=abcdefghijk"
        )
        assertTrue(result is ResolveOutcome.Failed)
        assertEquals(YouTubeAccessFailurePolicy.userMessage, (result as ResolveOutcome.Failed).message)
        assertEquals(0, fallback.calls)
    }

    @Test
    fun audioOnlyResolutionUsesFallbackWhenPrimaryAudioUrlIsNotSecure() = runBlocking {
        val video = app.vidxtube.core.model.Video(
            "id", "title", null, null, null, null,
            url = "https://www.youtube.com/watch?v=abcdefghijk"
        )
        val primary = FakeProvider("newpipe", ResolveOutcome.Resolved(
            video,
            listOf(app.vidxtube.core.model.StreamVariant(
                "http://cdn.test/audio.m4a", "audio/mp4", null, 128_000L, true
            )),
            "newpipe"
        ))
        val fallback = FakeProvider("yt-dlp", ResolveOutcome.Resolved(
            video,
            listOf(app.vidxtube.core.model.StreamVariant(
                "https://cdn.test/audio.m4a", "audio/mp4", null, 128_000L, true
            )),
            "yt-dlp"
        ))

        val result = VideoExtractionRepository(primary, fallback).resolveAudioOnly(video.url)

        assertTrue(result is ResolveOutcome.Resolved)
        assertEquals("yt-dlp", (result as ResolveOutcome.Resolved).provider)
        assertEquals(1, primary.calls)
        assertEquals(1, fallback.calls)
    }

    @Test
    fun audioOnlyResolutionDoesNotCallFallbackWhenPrimaryHasAudio() = runBlocking {
        val video = app.vidxtube.core.model.Video(
            "id", "title", null, null, null, null,
            url = "https://www.youtube.com/watch?v=abcdefghijk"
        )
        val primary = FakeProvider("newpipe", ResolveOutcome.Resolved(
            video,
            listOf(app.vidxtube.core.model.StreamVariant(
                "https://cdn.test/audio.webm", "audio/webm", null, 160_000L, true
            )),
            "newpipe"
        ))
        val fallback = FakeProvider("yt-dlp", ResolveOutcome.Failed("must not run", false))

        val result = VideoExtractionRepository(primary, fallback).resolveAudioOnly(video.url)

        assertTrue(result is ResolveOutcome.Resolved)
        assertEquals(1, primary.calls)
        assertEquals(0, fallback.calls)
    }

    @Test
    fun audioOnlyResolutionFailsClearlyWhenNeitherProviderReturnsAudio() = runBlocking {
        val video = app.vidxtube.core.model.Video(
            "id", "title", null, null, null, null,
            url = "https://www.youtube.com/watch?v=abcdefghijk"
        )
        val primary = FakeProvider("newpipe", ResolveOutcome.Resolved(
            video,
            listOf(app.vidxtube.core.model.StreamVariant(
                "https://cdn.test/video.mp4", "video/mp4", 720, 1_000_000L, false
            )),
            "newpipe"
        ))
        val fallback = FakeProvider("yt-dlp", ResolveOutcome.Resolved(
            video,
            listOf(app.vidxtube.core.model.StreamVariant(
                "https://cdn.test/merged.mp4", "video/mp4", 720, 1_000_000L, false
            )),
            "yt-dlp"
        ))

        val result = VideoExtractionRepository(primary, fallback).resolveAudioOnly(video.url)

        assertTrue(result is ResolveOutcome.Failed)
        assertTrue((result as ResolveOutcome.Failed).message.contains("No genuine audio-only stream"))
        assertEquals(1, fallback.calls)
    }

    @Test
    fun thrownTransportFailureUsesFallback() = runBlocking {
        val primary = object : ExtractionProvider {
            override val id = "primary"
            override suspend fun resolve(url: String): ResolveOutcome {
                throw IOException("connection reset")
            }
        }
        val video = app.vidxtube.core.model.Video(
            "id", "title", null, null, null, null, url = "https://www.youtube.com/watch?v=abcdefghijk"
        )
        val fallback = FakeProvider("fallback", ResolveOutcome.Resolved(
            video,
            listOf(app.vidxtube.core.model.StreamVariant(
                "https://cdn.example/video.mp4", "video/mp4", 720, 1_000_000, false
            )),
            "yt-dlp"
        ))
        assertTrue(VideoExtractionRepository(primary, fallback).resolve(video.url) is ResolveOutcome.Resolved)
        assertEquals(1, fallback.calls)
    }

    @Test(expected = CancellationException::class)
    fun cancellationIsNeverConvertedIntoFallback() = runBlocking {
        val primary = object : ExtractionProvider {
            override val id = "primary"
            override suspend fun resolve(url: String): ResolveOutcome {
                throw CancellationException("caller cancelled")
            }
        }
        val fallback = FakeProvider("fallback", ResolveOutcome.Failed("must not run", false))
        VideoExtractionRepository(primary, fallback).resolve("https://www.youtube.com/watch?v=abcdefghijk")
        Unit // JUnit 4 test methods must compile to void.
    }

    @Test
    fun missingFallbackPreservesPrimaryFailure() = runBlocking {
        val primary = FakeProvider("primary", ResolveOutcome.Failed("network timeout", true))
        val result = VideoExtractionRepository(primary).resolve("https://example.test/watch")
        assertTrue(result is ResolveOutcome.Failed)
        assertEquals("network timeout", (result as ResolveOutcome.Failed).message)
        assertEquals(1, primary.calls)
    }
}
