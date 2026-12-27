# InnerTubeX integration audit

**Audit date:** 2026-12-27  
**Upstream:** https://github.com/MetrolistGroup/innertubex  
**Reviewed upstream revision:** `9470423464f7ed4de400810feb8bb3a42f2b7303`  
**Upstream license:** GPL-3.0  
**Published coordinate documented upstream:** `com.github.MetrolistGroup.innertubex:innertubex:v0.14.0` (JitPack)

## Decision

**Do not add InnerTubeX as a runtime dependency in this batch.** It is a promising reference and possible future integration, but adding it now would introduce a second, overlapping extraction/SABR stack before the app has an adapter boundary and compatibility tests. A dependency declaration alone would not integrate its token lifecycle or make our Media3 player consume its SABR streams.

This is a deliberate integration gate, not a claim that the library is unusable.

## What was verified

- Upstream README documents Android `WebViewTokenProvider(context)`, `YouTubeStreams`, and the `PlayableStream.Direct`, `Hls`, and `Sabr` result variants.
- The documented SABR interface exposes independent audio and video segment flows; the host must feed those segments into its playback pipeline and recreate flows when seeking.
- The Android token provider runs a WebView service in a separate `:potoken` process. The library manifest declares that service; the host Application is also created in that process, so app initialization must be process-aware.
- The documented JitPack coordinate is versioned `v0.14.0`. Upstream explicitly warns that its 0.x API can break and recommends exact version pins.
- The source repository is GPL-3.0. VidXtube must retain GPL-compatible distribution and attribution obligations if source is copied or the dependency is shipped.
- Upstream changelog describes late PO-token attachment and SABR stream changes. This confirms that a simplistic one-shot token adapter would be incomplete.

## Compatibility and security gates

1. Resolve the exact JitPack artifact and its complete transitive graph in CI before changing production dependencies. Do not rely on a moving `main` branch or unpinned version.
2. Compare upstream Kotlin, coroutines, Ktor, Android Gradle Plugin, minSdk and Media3 expectations against this repository. The app currently has its own OkHttp-based transport and a separate SABR module; avoid silently shipping two HTTP stacks or duplicate protocol owners.
3. Review the exact release source and dependency licenses, including QuackJS and Android manifest/service declarations. Record notices and source-offer obligations before distribution.
4. Implement an app-owned adapter behind the existing extractor interface. It must map direct/HLS/SABR outcomes without leaking cookies, token bytes, signed endpoints, or streamer configuration into intents, persistence, or logs.
5. Run token mint/expiry/invalidation tests and process-death tests. A WebView token service failure must remain a typed playback failure, not trigger identity spoofing, proxy rotation, cookie scraping, or fabricated tokens.
6. Implement a Media3 bridge that handles separate audio/video tracks, bounded segment buffering, partial-segment ordering, seek by stream recreation, cancellation, quality selection, and A/V synchronization. The upstream README's sample feed callbacks are host hooks, not a Media3 integration.
7. Keep DASH/HLS/progressive fallback intact whenever SABR is unsupported, missing, expired, or rejected.
8. Require public-video Android device tests for cold start, first frame, seek, quality switch, audio/video sync, token refresh, and recovery before enabling SABR by default.

## Repository-specific findings

- VidXtube already has a primary NewPipe extraction path and an embedded yt-dlp fallback. It also has its own bounded UMP parser, transport, segment pipes, indexes, and coordinator. InnerTubeX would overlap with much of this functionality.
- The current `SabrPoTokenProvider` is only an interface. The current reload-player-response adapter is also an interface/contract, not a live implementation.
- The current SABR coordinator and per-track DataSources do not yet form a complete Media3 MediaSource/MediaPeriod scheduler.
- The current `ResolveOutcome.Resolved.sabr` metadata is ephemeral. Any adapter must preserve this boundary and must not serialize sensitive SABR session data through exported Android intents.
- No ordinary playback path should be switched to SABR until the full Media3 bridge and device matrix pass.

## Recommended implementation sequence

**A. Dependency proof (isolated spike):** resolve the pinned artifact in a dedicated CI job or temporary integration branch; inspect the merged manifest and dependency graph; do not yet add it to the production APK.

**B. Token adapter:** construct one process-lifetime provider, use application context, make the token service process safe, expose typed mint/expiry/invalidation outcomes, and test cancellation and refresh. Never mint or cache tokens outside their documented identity/expiry scope.

**C. Extractor adapter:** use a single owner for player requests and client selection. Do not run InnerTubeX and NewPipe as competing primary resolvers for the same request. Preserve the existing alternate engine only as a controlled fallback.

**D. Media3 bridge:** implement a tested sample/MediaSource that consumes both track flows with bounded queues and explicit lifecycle/seek handling.

**E. Rollout:** feature-gate SABR, collect redacted diagnostics, retain DASH/HLS fallback, and only enable by default after device verification.

## Status

This audit is complete. **No InnerTubeX runtime dependency, BotGuard provider, live /player reloader, Onesie implementation, or playable SABR MediaSource is claimed by this commit.** Those require the gates above and their own compile, test, and device evidence.
