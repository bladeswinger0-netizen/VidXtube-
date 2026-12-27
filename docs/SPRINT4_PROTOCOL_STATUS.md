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
- Batch 1 is not complete yet: the extractor path needs CI compile/test verification, and ReloadPlaybackContext/part-46 is still opaque. A reload callback contract and typed decoder must be implemented before claiming full UMP session lifecycle coverage.


- Focused tests cover proof-token fail-closed behaviour, endpoint/config redaction, and rejection of unsafe manifest URL schemes. CI is explicitly enabled for this working branch.

## Current protocol alignment

Compared with LuanRT/googlevideo source revision 3909ef1 (2026-11-30), the SABR request uses application/x-protobuf, application/vnd.yt-ump and accept-encoding: identity. This transport deliberately requests identity encoding. We are not adding the old, unmaintained org.brotli:dec 0.1.2 artifact to this path; a separate Brotli feature needs a real endpoint that negotiates br and a maintained Android-compatible decoder.

## Still required before Sprint 4 is complete

1. A working, supported BotGuard/PoToken minting implementation and refresh lifecycle.
2. ReloadPlaybackContext handling that obtains a fresh player response and replaces streaming URL/ustreamer config.
3. Onesie prewarming request construction, crypto/config handling and response parsing.
4. A Media3 DataSource that schedules SABR requests, maps formats and emits initialization plus media segments in order.
5. Real public-video sample playback on Android, including seek, quality changes, audio/video synchronization and expired-token recovery.

The current UMP processor remains metadata-oriented and does not execute server scheduling/cancellation policies. No SABR sample playback is claimed complete.
