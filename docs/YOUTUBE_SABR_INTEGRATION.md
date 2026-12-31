# YouTube SABR integration assessment

Status: runtime metadata handoff, Media3 source construction, recovery routing and proof-token lifecycle are implemented. CI and physical-device validation remain separate release gates.

## What the current application has

The current extractor dependency is the upstream TeamNewPipe NewPipeExtractor release. Its current public stream model used by VidxSrot exposes direct progressive/video-only/audio URLs and an HLS URL. The standard NewPipe provider does not expose SABR session metadata. The configured tertiary InnerTubeX provider now supplies the SABR server URL, UStreamer configuration, track inventory and any token returned by its Android WebView token provider.

The current player is Media3-based. It merges direct video and audio resources with ProgressiveMediaSource + MergingMediaSource. This is not a DASH MPD parser and is not a SABR/UMP client.

## Verified upstream reference

PipePipeExtractor contains a YouTube SABR extractor implementation and exposes YoutubeSabrInfo, including serverAbrStreamingUrl and videoPlaybackUstreamerConfig. Its extractor also implements the UMP request/session protocol. LibreTube's player has a separate Media3 SABR implementation (manifest, media period, chunk source and UMP parser).

## Integration constraints

- Do not substitute PipePipeExtractor as a drop-in dependency without a compatibility build. Its current project build targets Java 25 and brings a changed extractor API plus protobuf/Wire dependencies; VidxSrot's Android modules target Java 17.
- SABR playback requires both the extractor-side session metadata and a complete UMP client/player data-source implementation. Adding only the server URL or a Media3 dependency would not make playback work.
- Keep live streams on the existing supported path until SABR live behavior is independently implemented and tested.
- Preserve the current progressive and HLS fallback paths.
- Do not claim SABR support until format initialization, UMP part parsing, segment delivery, seek, track selection, token/session handling and real YouTube playback have been validated.

## Remaining validation boundary

The isolated SABR module, extractor bootstrap, in-process handoff, Media3 source and service recovery path are now connected. Remaining release work is CI verification, captured-protocol regression coverage where fixtures are legally and technically available, and physical-device validation of real VOD playback, seeking, token availability, recovery and fallback.

## Detailed source audit (December 2026)

The reference implementation is not a small player extension. LibreTube's current implementation is split across:
- `SabrManifest`: turns SABR stream metadata into video/audio adaptation sets.
- `SabrClient`: UMP requests, protobuf messages, playback cookies, streamer contexts, format initialization, segment state, buffering, seeking, and proof-of-origin token handling.
- `SabrMediaSource` and `SabrMediaPeriod`: Media3 lifecycle, track groups, track selection, period loading and seeking.
- `SabrChunkSource` and `DefaultSabrChunkSource`: segment scheduling, initialization chunks, adaptive selection and Media3 chunk extraction.
- `SabrDataSource`: bridges UMP-delivered media segments into Media3's extractor pipeline.
- Generated protobuf classes for UMP/SABR message types.

LibreTube currently depends on its own NewPipeExtractor fork (commit `894ae97`) rather than the unmodified upstream NewPipeExtractor release used by VidxSrot. Its player also depends on protobuf generation/runtime and a PoToken provider. This is important: simply changing VidxSrot's NewPipe dependency or copying `SabrClient.kt` will not compile or provide a complete player.

PipePipeExtractor's inspected release line is `v5.7.1`; its current Gradle build declares Java 25 and additional dependencies including Wire-generated protobuf classes, OkHttp 5.4.0, Bouncy Castle and Brotli. VidxSrot's CI currently compiles with Java 21 and its Android modules target JVM 17. Treating that extractor as a drop-in dependency is therefore unsafe without a deliberate compatibility build and dependency verification update.

## Safe implementation sequence

1. Select one extractor fork/commit and prove it can be built for VidxSrot's Android/JVM target without breaking the existing NewPipe provider.
2. Extend the internal extraction result with a typed SABR descriptor only when both required fields and a usable format list are present. Never infer a SABR URL from ordinary stream URLs.
3. Port the UMP protocol client and generated messages with license notices and deterministic captured fixtures; handle PoToken availability as an explicit capability, not a hard-coded bypass.
4. Port the Media3 manifest, media source, media period, chunk source and data source as one coherent feature. Add seek, adaptive-switch, buffer, malformed-response, timeout and session-refresh tests.
5. Gate SABR to eligible non-live videos. If metadata, token, protocol negotiation or media loading fails, fall back to the existing progressive/HLS path without losing the requested playback position.
6. Validate real YouTube playback on a physical device before exposing SABR as an enabled delivery mode.

Until those steps are complete, the existing progressive/HLS playback remains the supported path and SABR remains an engineering target, not a shipped feature.

## Implementation progress

The isolated `:core:sabr` Android library module is now registered. Its first protocol component is `UmpPartReader`, a bounded UMP envelope decoder with compact-integer framing, truncation checks, maximum part size and part-count limits. Unit fixtures cover all compact-integer width boundaries, multiple parts, binary payload preservation, truncation and configured resource limits.

This is a protocol foundation only. It does not yet parse SABR protobuf payloads, establish an HTTP session, generate PoTokens, fetch media segments or provide a Media3 source. Normal playback is not routed through this module.


## UMP framing and media assembly milestone

The current implementation now includes a bounded outbound UMP frame writer, a segment collector, and an incremental response processor. The writer emits only the UMP outer type/length/payload envelope; it does not construct `VideoPlaybackAbrRequest` or any other SABR request protobuf.

`SabrUmpResponseProcessor` consumes arbitrary network chunks through the existing incremental `UmpFrameReader`, dispatches known metadata through `UmpProtocolDecoder`, and assembles interleaved MEDIA payloads by the one-byte header ID until the matching MEDIA_END. It returns completed byte-preserving segments and decoded control parts to a future session coordinator.

Resource limits are explicit: 8 MiB per incoming UMP part, 16 MiB per assembled segment, 32 MiB aggregate buffered media, and 32 active segments by default. End-of-response validation rejects incomplete frames and unfinished segments. Declared segment length is surfaced as a match/mismatch signal rather than silently truncating or rewriting payloads.

This milestone deliberately does not decompress media, rewrite MP4/WebM containers, apply next-request/cancellation/redirect policies, issue network requests, mint or acquire tokens, follow prewarm URLs, or expose a Media3 DataSource. Those operations require a verified request/session contract and real protocol fixtures. See [SABR_UMP_PIPELINE_MILESTONE.md](SABR_UMP_PIPELINE_MILESTONE.md) for API boundaries and test coverage.



## Passive session policy metadata milestone

The response pipeline now retains bounded snapshots of NextRequestPolicy (part 35) and RequestCancellationPolicy (part 53). The playback-cookie field is dropped at the session-store boundary. Cancellation and scheduling values are metadata only: no requests are scheduled, throttled, retried, or cancelled by this layer. See [SABR_SESSION_POLICY_METADATA_MILESTONE.md](SABR_SESSION_POLICY_METADATA_MILESTONE.md).


## Batch 3 lifecycle hardening (December 31, 2026)

The isolated coordinator now accepts an optional `SabrOnesiePrewarmer`. When a response contains a decoded `PrewarmConnection` control part, the coordinator passes the advertised URL to the prewarmer. The prewarmer schedules a bounded asynchronous HEAD request only for HTTPS `googlevideo.com` hosts (including subdomains), rejects credentials/fragments/non-default ports, and does not follow redirects. A scheduled request is only a connection warm-up; its response is never treated as proof of authorization or playback success. The prewarmer remains optional and must be explicitly injected by a future runtime integration.

Proof-token handling now treats a non-null provider array as a one-shot transferred buffer: the coordinator copies it and zeroes the provider-returned array immediately. Its private copy is zeroed after request serialization and also on intervening validation failures. This reduces in-memory lifetime but does not supply a token issuer. The Android integration uses InnerTubeX's WebViewTokenProvider. Token availability and server acceptance remain dependent on the current upstream flow, device and session; the app does not fabricate tokens.

The checked-in `streamer_context.proto` schema defines `po_token` at field 2 and does not define a `visitorData` field. No undocumented protobuf field is added. Visitor data must only be introduced through a verified supported player-request/session contract when an upstream provider exposes it.

Dual-organ lifecycle tests now cover cancellation during handoff, retry after cancellation, and serialized concurrent morph requests. These tests validate the coordinator contract; they do not claim to exercise physical audio focus or network handover on an Android device.

**Remaining validation boundary:** VidxLY now receives real SABR bootstrap metadata from the InnerTubeX fallback provider and routes it through the in-process registry into the SABR Media3 source. Service recovery can rebuild that source from refreshed metadata. This is an implemented runtime path, not proof that all videos or networks are eligible. Physical-device validation of real VOD playback, seeking, token acceptance, recovery and progressive/HLS fallback remains outstanding. No undocumented visitor-data field has been added.


## Runtime handoff and recovery hardening

The normal extraction path already has a real tertiary InnerTubeX provider with its Android
WebView token provider. When that provider returns a SABR bootstrap, the app passes its
typed metadata through the in-process registry to VidxLY's playback service; the service
constructs the Media3 SABR source. NewPipe and yt-dlp remain the first two extraction choices.

The service recovery path now uses the same three-provider order. If a refreshed result
contains a SABR bootstrap, recovery rebuilds the SABR MediaSource at the latest captured
position instead of passing its internal SABR URI sentinel to Media3's ordinary HTTP
source factory. If the refreshed result is progressive, HLS or merged DASH, the existing
recovery path remains in use. Live SABR remains rejected by the VOD source factory.

Proof-token ownership is explicitly one-shot across the model, registry and source factory:
the extractor bootstrap token is wiped after the metadata object copies it; the metadata
object transfers a copy once and wipes its private buffer; the source factory wipes the
transferred temporary after SabrStreamInfo copies it; and expired or discarded registry
entries wipe any token they still own. A bootstrap that declares a proof token mandatory
but contains none fails closed before source creation.

This closes the Android runtime metadata/recovery handoff boundary. It does not assert
that every YouTube video is SABR-eligible or that every account/network can obtain a token.
The Android WebView token provider is the actual provider in use; token availability and
server acceptance remain runtime-dependent. Device-level playback, seek and recovery
against real videos still require physical-device validation.


## Swarlyx audio-only extraction and handoff hardening

The audio-only resolver now uses the same provider order without pretending that a video-capable response is an audio-only result. Providers implementing `AudioOnlyExtractionProvider` receive an explicit audio-only request; InnerTubeX implements this contract by setting `ContentHints.wantVideo=false`. NewPipe and yt-dlp retain their existing resolution path, and the InnerTubeX tertiary path is attempted only after retryable failures or providers that return no genuine audio-only rendition. Explicit non-retryable failures remain terminal and are not bypassed.

The audio-only tertiary route accepts a SABR result only when the returned variant is marked audio-only. This does not guarantee that InnerTubeX can return an audio-only SABR bootstrap for every recording; upstream availability remains variable. The normal video and audio-only provider paths are covered by repository unit tests, including circuit-breaker and access-control behavior.

The same-process SABR registry is now synchronized and strictly bounded at eight pending entries. Registration overflow clears the rejected metadata token, discard/expiry/service destruction clear pending tokens, and command-construction or service-start failures discard the registry entry. The service takes the registry entry only immediately before source construction. If the entry has expired or was lost across process recreation, an internal `sabr://` sentinel is rejected rather than sent to the ordinary HTTP media source factory. Stale extraction requests and rejected audio-only matches also clear their unconsumed proof token.

These checks harden ownership and failure behavior; they do not replace device validation. The final runtime acceptance criteria remain real-device playback of representative VOD and audio-only tracks, quality selection, seek, service restart, expired-session recovery, and fallback to supported progressive/HLS sources.


Swarlyx now uses this same runtime path for eligible audio-only SABR results. Its extractor resolves a genuine audio-only stream through NewPipe, yt-dlp and the explicit InnerTubeX audio-only provider path. When InnerTubeX returns an audio-only SABR bootstrap, Swarlyx transfers the opaque metadata through its own bounded registry and asks its independent MediaSession service to construct the SABR MediaSource. VidxLY and Swarlyx have separate registry namespaces and independent player instances; destroying one service does not wipe the other's pending handoffs. Progressive audio continues through the original MediaController path. Runtime playback errors are surfaced through the Swarlyx controller listener.
