# YouTube SABR integration assessment

Status: **runtime wiring is implemented for eligible VOD and audio-only results; CI and physical-device acceptance remain release gates.**

## Runtime architecture

The application keeps its existing extraction priority:

1. NewPipeExtractor for the primary progressive/HLS/DASH extraction path.
2. yt-dlp as the secondary fallback.
3. InnerTubeX as the tertiary provider, with its Android `WebViewTokenProvider` and SABR-capable stream resolver.

The normal VidxLY path can carry typed SABR bootstrap metadata from InnerTubeX through an in-process, bounded registry into the VidxLY playback service. The service constructs the Media3 SABR source rather than passing the internal `sabr://` sentinel to an ordinary HTTP source factory. Refreshed metadata is used during eligible service recovery; progressive, HLS and merged DASH recovery retain their existing paths.

Swarlyx has a separate audio-only extraction route. It requests `wantVideo=false`, accepts only a genuine audio-only rendition, and can use the same InnerTubeX SABR-capable fallback. Eligible SABR metadata is handed through a Swarlyx-specific registry namespace to the independent Swarlyx MediaSession service. Progressive audio continues through its existing MediaController route. VidxLY and Swarlyx registry cleanup is isolated so one service cannot wipe the other's pending handoffs.

## SABR source and protocol boundaries

The app's runtime SABR Media3 source is supplied by the integrated NewTube SABR engine and constructed by `SabrPlaybackSourceFactory`. The app validates VOD-only metadata, supported container/codec tracks, client identity, duration and token requirements before creating the source. Live SABR remains rejected by this VOD source factory.

The separate `:core:sabr` module contains the app's bounded UMP framing/response-processing and session-policy work. It is a protocol foundation and is not itself the runtime Media3 source or a claim that every SABR operation has been reimplemented there. Do not conflate those two layers.

## Token and handoff safety

- The Android token source is InnerTubeX's `WebViewTokenProvider`; the app does not fabricate proof-of-origin tokens or claim universal token availability.
- Proof-token bytes are transferred through typed in-memory metadata and bounded service-specific registries. They are not placed in Intents or durable playback checkpoints.
- Temporary token buffers are copied only at ownership boundaries and wiped after use, validation failure, discard, expiry or service cleanup.
- A bootstrap that requires a proof token but has none fails closed.
- Registry entries are bounded and expire; service-start failures discard the associated handoff.
- The internal `sabr://` URI is only an opaque routing sentinel. It must never reach the ordinary HTTP data source.
- The checked-in `streamer_context.proto` schema defines `po_token` at field 2 and has no `visitorData` field. No undocumented protobuf field is added.

## Onesie prewarming

The isolated coordinator accepts an optional `SabrOnesiePrewarmer`. It validates server-advertised HTTPS `googlevideo.com` URLs, rejects credentials, fragments and non-default ports, disables redirects, and performs a bounded best-effort HEAD warm-up. A warm-up response is never treated as proof of authorization or playback success. Runtime injection remains optional and is not a release prerequisite.

## Automated coverage

The repository includes tests for:
- Primary/secondary/tertiary provider ordering and retryable versus non-retryable failures.
- Audio-only provider dispatch, no-audio fallback and preservation of access-control failures.
- SABR metadata/registry token lifecycle, bounded handoffs and VidxLY/Swarlyx namespace isolation.
- UMP framing, truncation, payload preservation, segment assembly and configured resource limits.
- Organ handoff ordering, cancellation and concurrent morph serialization.

Source-integrity checks must assert the current SABR-capable Swarlyx route rather than obsolete assumptions that Swarlyx only accepts progressive HTTP audio. JVM tests, lint, APK builds and SQLCipher instrumentation are independent CI gates.

## Release acceptance still required

Automated source and unit tests do not prove live YouTube service compatibility. Physical-device testing is still required for representative VOD and audio-only tracks, including:
- Real playback with and without an available proof token.
- Seek and resume-position preservation.
- Track/quality selection where supported by the source.
- Service destruction/recreation and expired-session recovery.
- Progressive/HLS/DASH fallback after SABR resolution or loading failure.
- Independent VidxLY and Swarlyx playback, notification and audio-focus behavior.

Do not mark SABR fully validated or Batch 3 release-complete until the current commit has green CI and the device acceptance cases above have been exercised. NewPipe and yt-dlp remain the supported fallback paths; eligibility and upstream token acceptance can vary by video, account, device and network.

## Reference implementation notes

SABR is a full session and media-delivery protocol, not just a media URL. Reference implementations separate extractor metadata, UMP requests/responses, protobuf messages, session state, media-source lifecycle, track selection, chunk delivery and seeking. The app's integrated NewTube engine supplies the runtime Media3 SABR source; the local `:core:sabr` module's UMP framing work is complementary and should not be described as a complete replacement for that engine.

Do not substitute a different extractor fork as a drop-in dependency without a compatibility build, dependency/license review and a verified Android/JVM target. Do not add undocumented request fields or bypass access-control challenges. Keep all claims tied to the code paths and test evidence actually present in the repository.
