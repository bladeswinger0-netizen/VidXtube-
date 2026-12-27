# InnerTubeX token-provider integration audit

Audit date: 2026-12-27

## Exact upstream revision examined

- Repository: `MetrolistGroup/innertubex`
- Tag: `v0.14.0`
- Dereferenced commit: `8d6cfd71e7342a3b6741a382d9fc6edf92a1fdde`

## What the Android artifact actually provides

The Android artifact exposes the public `TokenProvider` contract and `PoTokenResult` data model. The provider contract requires an implementation to supply `getPoToken(videoId, visitorData, cookie)`; it does not itself mint tokens. `PoTokenResult` carries player-request and streaming-data token strings plus visitor data. It does not expose a token expiry timestamp.

The tag's `TokenProvider.kt` also defines a TV bearer credential contract, but that is a host-acquired credential interface, not an automatic credential issuer. It is not a drop-in anonymous PoToken implementation.

## Concrete implementation found in upstream source

The only concrete implementation located in the inspected tag is `HarnessTokenProvider` under the separate `harness` source set/module. It owns an isolated Chromium browser runtime and performs a web-page attestation / integrity-token flow before invoking the token minter. It is not part of the Android library artifact and depends on harness browser infrastructure.

That implementation is deliberately **not copied or enabled in VidXtube**. The project will not implement BotGuard/attestation circumvention, fabricate tokens, impersonate clients, rotate proxies, or copy browser cookies. A public interface or a successful API compile is not evidence that a supported Android token issuer exists.

## VidXtube integration status

- The exact Android AAR resolves and its public API smoke source compiles in CI.
- VidXtube's SABR coordinator requires an injected token provider whenever extracted metadata says a proof token is required.
- Missing, empty, or oversized tokens now fail closed before a SABR network request. Accepted token bytes are copied before request encoding.
- Tokens remain in memory only; no token values are logged or persisted.
- The current adapter contract does not carry expiry metadata. No token cache or cross-session reuse is implemented.

## Decision and next gate

Keep the normal NewPipe / yt-dlp extraction and DASH/HLS playback paths as the supported playback route. SABR remains unavailable when the metadata requires a proof token and no legitimate supported provider is available.

Before SABR can be enabled, a concrete provider must have a documented, legitimate Android-compatible acquisition path, explicit visitor/session scoping, expiry and invalidation semantics, and deterministic tests. After that, the independent `/player` reload adapter and Media3 source/period scheduler still require implementation and real-device validation.

This audit is a boundary and safety decision, not a claim of working SABR playback.
