# Sprint 4 — SABR protocol integration status

## Implemented foundation

- Bounded UMP framing, protobuf subset decoding and request encoding.
- Incremental response pumping, transport cancellation/generation isolation and segment assembly.
- Session context, request-policy, format-initialization and segment-index stores.
- Optional Proof-of-Origin token bytes are now encoded into verified StreamerContext field 2. SabrPoTokenProvider defines the boundary for a real token minter; it does not pretend to mint tokens itself.


## Batch 1 integration (in progress)

- NewPipe's real DASH MPD URL is now inspected by a bounded, best-effort metadata extractor. It accepts HTTPS manifest URLs only, caps the manifest at 2 MiB, parses the SABR supplemental property through the hardened parser, and never blocks ordinary DASH/HLS/progressive playback when SABR metadata is absent.
- The resolved-video model carries an ephemeral SABR descriptor. Its endpoint and streamer configuration are redacted from string rendering and are not persisted.
- `:core:sabr` now has an initial UMP session coordinator. It validates the video ID and selected audio/video itags against the extracted manifest, builds the verified protobuf request, includes only context snapshots, uses the validated HTTPS endpoint, and delegates to the existing redirect-disabled cancellable transport.
- When manifest metadata indicates proof-token material is needed, the coordinator requires an injected supported provider. Missing provider/token fails closed before network I/O; no dummy token is generated.
- The upstream PipePipeExtractor fork was not imported: its current initialization path globally trusts all TLS certificates/hostnames. That is unacceptable for the app. The integration instead uses the existing NewPipe extractor's DASH manifest output and VidXtube's own hardened SABR transport.
- Batch 1's initial extractor/session integration now passes the complete GitHub Android CI pipeline (unit tests, lint, debug APK and unsigned release APK). This is build evidence, not device playback evidence.
- UMP part 46 now has a schema-backed bounded decoder for `ReloadPlaybackContext.reload_playback_params.token`; token values are redacted from string rendering. `startWithReload` accepts an injected ordinary `/player` reloader, validates fresh metadata and format selection through the normal request path, and limits reload attempts to two. Per-response buffers reset while session contexts, policies and request numbering survive.
- The actual `/player` reload adapter is not wired yet: NewPipe's public extractor API does not expose `reloadPlaybackContext`, so the callback must be implemented against a supported player endpoint before this path is production-ready.


- Focused tests cover proof-token fail-closed behaviour, endpoint/config redaction, and rejection of unsafe manifest URL schemes. CI is explicitly enabled for this working branch.

## Current protocol alignment

Compared with LuanRT/googlevideo source revision 3909ef1 (2026-11-30), the SABR request uses application/x-protobuf, application/vnd.yt-ump and accept-encoding: identity. This transport deliberately requests identity encoding. We are not adding the old, unmaintained org.brotli:dec 0.1.2 artifact to this path; a separate Brotli feature needs a real endpoint that negotiates br and a maintained Android-compatible decoder.

## Still required before Sprint 4 is complete

1. A working, supported BotGuard/PoToken minting implementation and refresh lifecycle.
2. Wire and test a supported `/player` reloader that sends the decoded `reloadPlaybackContext` token and returns fresh streaming URL/ustreamer config/format inventory.
3. Onesie prewarming request construction, crypto/config handling and response parsing.
4. A production Media3 MediaSource/MediaPeriod scheduler that performs sequential SABR rounds, coordinates independent audio/video DataSources, handles initialization/media ordering, seek and server scheduling policies. A bounded segment pipe, callback-based response pump, transport handoff and Media3 DataSource now provide the lower-level byte bridge, but do not constitute the complete scheduler.
5. Real public-video sample playback on Android, including seek, quality changes, audio/video synchronization and expired-token recovery.

The response pump can hand completed segments directly to bounded pipes instead of retaining the full response batch. `SabrMedia3DataSource` exposes each selected track to Media3, and the coordinator routes selected audio/video itags to independent pipes. `openStreamingSession` now owns the producer coroutine and returns the per-track pipes immediately, allowing Media3 readers to consume data while the UMP response is still arriving; closing the session cancels the producer and all track readers. Each track factory is single-consumer by design. The app-level MediaSource/MediaPeriod scheduler, sequential request-policy execution, seek integration and device playback remain outstanding. No SABR sample playback is claimed complete.
