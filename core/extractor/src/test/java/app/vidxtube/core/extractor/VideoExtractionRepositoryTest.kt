package app.vidxtube.core.extractor

import app.vidxtube.core.model.ResolveOutcome
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoExtractionRepositoryTest {

    @Test
    fun thirdExtractorRunsOnlyAfterRetryablePrimaryAndSecondaryFailures() = runBlocking {
        val video = app.vidxtube.core.model.Video(
            "abcdefghijk", "title", null, null, null, null,
            url = "https://www.youtube.com/watch?v=abcdefghijk"
        )
        val primary = FakeProvider("newpipe", ResolveOutcome.Failed("primary timeout", true))
        val secondary = FakeProvider("yt-dlp", ResolveOutcome.Failed("secondary timeout", true))
        val tertiary = FakeProvider("innertubex", ResolveOutcome.Resolved(
            video,
            listOf(app.vidxtube.core.model.StreamVariant(
                "https://cdn.example/video.mp4", "video/mp4", 720, 1_000_000L, false
            )),
            "innertubex"
        ))

        val result = VideoExtractionRepository(primary, secondary, tertiary = tertiary)
            .resolve(video.url)

        assertTrue(result is ResolveOutcome.Resolved)
        assertEquals(1, primary.calls)
        assertEquals(1, secondary.calls)
        assertEquals(1, tertiary.calls)
    }

    @Test
    fun tertiaryRunsAfterThrownSecondaryTransportFailure() = runBlocking {
        val video = app.vidxtube.core.model.Video(
            "abcdefghijk", "title", null, null, null, null,
            url = "https://www.youtube.com/watch?v=abcdefghijk"
        )
        val primary = FakeProvider("newpipe", ResolveOutcome.Failed("primary timeout", true))
        val secondary = object : ExtractionProvider {
            override val id = "yt-dlp"
            override suspend fun resolve(url: String): ResolveOutcome {
                throw IOException("secondary connection reset")
            }
        }
        val tertiary = FakeProvider("innertubex", ResolveOutcome.Resolved(
            video,
            listOf(app.vidxtube.core.model.StreamVariant(
                "https://cdn.test/video.mp4", "video/mp4", 720, 1_000_000L, false
            )),
            "innertubex"
        ))

        val result = VideoExtractionRepository(primary, secondary, tertiary = tertiary)
            .resolve(video.url)

        assertTrue(result is ResolveOutcome.Resolved)
        assertEquals(1, tertiary.calls)
    }

    @Test
    fun tertiaryRunsWhenPrimaryAndSecondaryResolveWithoutPlayableStreams() = runBlocking {
        val video = app.vidxtube.core.model.Video(
            "abcdefghijk", "title", null, null, null, null,
            url = "https://www.youtube.com/watch?v=abcdefghijk"
        )
        val empty = ResolveOutcome.Resolved(video, emptyList(), "empty")
        val primary = FakeProvider("newpipe", empty)
        val secondary = FakeProvider("yt-dlp", empty)
        val tertiary = FakeProvider("innertubex", ResolveOutcome.Resolved(
            video,
            listOf(app.vidxtube.core.model.StreamVariant(
                "https://cdn.test/video.mp4", "video/mp4", 720, 1_000_000L, false
            )),
            "innertubex"
        ))

        val result = VideoExtractionRepository(primary, secondary, tertiary = tertiary)
            .resolve(video.url)

        assertTrue(result is ResolveOutcome.Resolved)
        assertEquals(1, tertiary.calls)
    }

    @Test
    fun thirdExtractorDoesNotRunAfterNonRetryableSecondaryFailure() = runBlocking {
        val primary = FakeProvider("newpipe", ResolveOutcome.Failed("primary timeout", true))
        val secondary = FakeProvider("yt-dlp", ResolveOutcome.Failed("access denied", false))
        val tertiary = FakeProvider("innertubex", ResolveOutcome.Failed("must not run", false))

        val result = VideoExtractionRepository(primary, secondary, tertiary = tertiary)
            .resolve("https://www.youtube.com/watch?v=abcdefghijk")

        assertTrue(result is ResolveOutcome.Failed)
        assertEquals(1, secondary.calls)
        assertEquals(0, tertiary.calls)
    }

    @Test
    fun ytDlpFallbackEnablesBundledQuickJsAndOfficialEjsScripts() {
        assertEquals(
            listOf("--no-warnings", "--no-playlist", "--js-runtimes", "quickjs", "--remote-components", "ejs:github"),
            YtDlpExtractionOptions.arguments
        )
    }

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
    fun primaryCircuitOpensAfterThresholdAndRoutesRequestsToFallback() = runBlocking {
        var now = 10_000L
        val primary = FakeProvider("primary", ResolveOutcome.Failed("temporary outage", true))
        val fallback = FakeProvider("fallback", ResolveOutcome.Failed("fallback unavailable", true))
        val breaker = ExtractionCircuitBreaker(2, 5_000L) { now }
        val repository = VideoExtractionRepository(primary, fallback, breaker)

        repeat(3) { repository.resolve("https://example.test/watch") }

        assertEquals(2, primary.calls)
        assertEquals(3, fallback.calls)
    }

    @Test
    fun primaryCircuitAutomaticallyHalfOpensAfterCooldown() = runBlocking {
        var now = 10_000L
        val primary = FakeProvider("primary", ResolveOutcome.Failed("temporary outage", true))
        val fallback = FakeProvider("fallback", ResolveOutcome.Failed("fallback unavailable", true))
        val breaker = ExtractionCircuitBreaker(2, 5_000L) { now }
        val repository = VideoExtractionRepository(primary, fallback, breaker)

        repeat(3) { repository.resolve("https://example.test/watch") }
        assertEquals(2, primary.calls)

        now += 5_001L
        repository.resolve("https://example.test/watch")

        assertEquals(3, primary.calls)
        assertEquals(4, fallback.calls)
    }

    @Test
    fun primarySuccessClosesCircuitAndResetsFailureCount() = runBlocking {
        var now = 10_000L
        var next: ResolveOutcome = ResolveOutcome.Failed("temporary outage", true)
        val primary = object : ExtractionProvider {
            override val id = "primary"
            var calls = 0
            override suspend fun resolve(url: String): ResolveOutcome {
                calls++
                return next
            }
        }
        val fallback = FakeProvider("fallback", ResolveOutcome.Failed("fallback unavailable", true))
        val breaker = ExtractionCircuitBreaker(2, 5_000L) { now }
        val repository = VideoExtractionRepository(primary, fallback, breaker)
        val video = app.vidxtube.core.model.Video("id", "title", null, null, null, null, url = "https://example.test/watch")
        val success = ResolveOutcome.Resolved(
            video,
            listOf(app.vidxtube.core.model.StreamVariant("https://cdn.test/v", "video/mp4", 720, 1_000_000L, false)),
            "primary"
        )

        repeat(2) { repository.resolve(video.url) }
        next = success
        now += 5_001L
        repository.resolve(video.url)
        next = ResolveOutcome.Failed("temporary outage", true)
        repository.resolve(video.url)
        repository.resolve(video.url)

        assertEquals(5, primary.calls)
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
        val primary = FakeProvider("primary", ResolveOutcome.Failed("temporary extractor parsing error", true))
        val fallback = FakeProvider("fallback", ResolveOutcome.Resolved(
            video, listOf(app.vidxtube.core.model.StreamVariant("https://cdn.test/v", "video/mp4", 1080, 1_000_000, false)), "yt-dlp"
        ))
        val result = VideoExtractionRepository(primary, fallback).resolve(video.url)
        assertTrue(result is ResolveOutcome.Resolved)
        assertEquals(1, fallback.calls)
    }



    @Test
    fun accessControlChallengeDoesNotTriggerAlternateExtractor() = runBlocking {
        val primary = FakeProvider("newpipe", ResolveOutcome.Failed(
            "Sign in to confirm you are not a bot", false
        ))
        val fallback = FakeProvider("yt-dlp", ResolveOutcome.Failed("must not run", false))
        val result = VideoExtractionRepository(primary, fallback).resolve(
            "https://www.youtube.com/watch?v=abcdefghijk"
        )
        assertTrue(result is ResolveOutcome.Failed)
        assertEquals("Sign in to confirm you are not a bot", (result as ResolveOutcome.Failed).message)
        assertEquals(1, primary.calls)
        assertEquals(0, fallback.calls)
    }

    @Test
    fun audioOnlyAccessControlChallengeDoesNotTriggerAlternateExtractor() = runBlocking {
        val primary = FakeProvider("newpipe", ResolveOutcome.Failed(
            "Sign in to confirm you are not a bot", false
        ))
        val fallback = FakeProvider("yt-dlp", ResolveOutcome.Failed("must not run", false))
        val result = VideoExtractionRepository(primary, fallback).resolveAudioOnly(
            "https://www.youtube.com/watch?v=abcdefghijk"
        )
        assertTrue(result is ResolveOutcome.Failed)
        assertEquals(1, primary.calls)
        assertEquals(0, fallback.calls)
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
    fun audioOnlyResolutionUsesTertiaryWhenPrimaryAndFallbackHaveNoAudio() = runBlocking {
        val video = app.vidxtube.core.model.Video(
            "abcdefghijk", "title", null, null, null, null,
            url = "https://www.youtube.com/watch?v=abcdefghijk"
        )
        val noAudio = ResolveOutcome.Resolved(
            video,
            listOf(app.vidxtube.core.model.StreamVariant(
                "https://cdn.test/video.mp4", "video/mp4", 720, 1_000_000L, false
            )),
            "newpipe"
        )
        val audio = ResolveOutcome.Resolved(
            video,
            listOf(app.vidxtube.core.model.StreamVariant(
                "sabr://vod/abcdefghijk", "audio/mp4", null, 128_000L, true
            )),
            "innertubex"
        )
        val primary = FakeProvider("newpipe", noAudio)
        val secondary = FakeProvider("yt-dlp", noAudio)
        var tertiaryCalls = 0
        val tertiary = object : AudioOnlyExtractionProvider {
            override val id = "innertubex"
            override suspend fun resolve(url: String): ResolveOutcome =
                ResolveOutcome.Failed("regular video extraction must not be used", false)
            override suspend fun resolveAudioOnly(url: String): ResolveOutcome {
                tertiaryCalls++
                return audio
            }
        }

        val result = VideoExtractionRepository(primary, secondary, tertiary = tertiary)
            .resolveAudioOnly(video.url)

        assertTrue(result is ResolveOutcome.Resolved)
        assertTrue((result as ResolveOutcome.Resolved).streams.any { it.isAudioOnly })
        assertEquals(1, primary.calls)
        assertEquals(1, secondary.calls)
        assertEquals(1, tertiaryCalls)
    }

    @Test
    fun openPrimaryCircuitRoutesAudioOnlyRequestDirectlyToTertiary() = runBlocking {
        val video = app.vidxtube.core.model.Video(
            "abcdefghijk", "title", null, null, null, null,
            url = "https://www.youtube.com/watch?v=abcdefghijk"
        )
        val primary = FakeProvider("newpipe", ResolveOutcome.Failed("must not run", true))
        var tertiaryCalls = 0
        val tertiary = object : AudioOnlyExtractionProvider {
            override val id = "innertubex"
            override suspend fun resolve(url: String): ResolveOutcome =
                ResolveOutcome.Failed("normal resolve must not run", false)
            override suspend fun resolveAudioOnly(url: String): ResolveOutcome {
                tertiaryCalls++
                return ResolveOutcome.Resolved(
                    video,
                    listOf(app.vidxtube.core.model.StreamVariant(
                        "sabr://vod/abcdefghijk", "audio/mp4", null, 128_000L, true
                    )),
                    id
                )
            }
        }
        val breaker = ExtractionCircuitBreaker(failureThreshold = 1, cooldownMs = 60_000L)
        breaker.recordRetryablePrimaryFailure()

        val result = VideoExtractionRepository(primary, circuitBreaker = breaker, tertiary = tertiary)
            .resolveAudioOnly(video.url)

        assertTrue(result is ResolveOutcome.Resolved)
        assertEquals(0, primary.calls)
        assertEquals(1, tertiaryCalls)
    }

    @Test
    fun audioOnlyTertiaryRunsAfterRetryableSecondaryFailure() = runBlocking {
        val video = app.vidxtube.core.model.Video(
            "abcdefghijk", "title", null, null, null, null,
            url = "https://www.youtube.com/watch?v=abcdefghijk"
        )
        val primary = FakeProvider("newpipe", ResolveOutcome.Failed("primary timeout", true))
        val secondary = FakeProvider("yt-dlp", ResolveOutcome.Failed("secondary timeout", true))
        var tertiaryCalls = 0
        val tertiary = object : AudioOnlyExtractionProvider {
            override val id = "innertubex"
            override suspend fun resolve(url: String): ResolveOutcome =
                ResolveOutcome.Failed("regular resolution must not run", false)
            override suspend fun resolveAudioOnly(url: String): ResolveOutcome {
                tertiaryCalls++
                return ResolveOutcome.Resolved(
                    video,
                    listOf(app.vidxtube.core.model.StreamVariant(
                        "sabr://vod/abcdefghijk", "audio/mp4", null, 128_000L, true
                    )),
                    id
                )
            }
        }

        val result = VideoExtractionRepository(primary, secondary, tertiary = tertiary)
            .resolveAudioOnly(video.url)

        assertTrue(result is ResolveOutcome.Resolved)
        assertEquals(1, tertiaryCalls)
    }

    @Test
    fun audioOnlyResolutionDoesNotUseTertiaryAfterNonRetryableFallbackFailure() = runBlocking {
        val primary = FakeProvider("newpipe", ResolveOutcome.Failed("temporary", true))
        val secondary = FakeProvider("yt-dlp", ResolveOutcome.Failed("access denied", false))
        val tertiary = FakeProvider("innertubex", ResolveOutcome.Failed("must not run", false))

        val result = VideoExtractionRepository(primary, secondary, tertiary = tertiary)
            .resolveAudioOnly("https://www.youtube.com/watch?v=abcdefghijk")

        assertTrue(result is ResolveOutcome.Failed)
        assertEquals(1, secondary.calls)
        assertEquals(0, tertiary.calls)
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
