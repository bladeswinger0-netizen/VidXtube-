# VidXtube NextGen blueprint integration

This branch starts the v2.0 engineering blueprint against the latest consolidated VidXtube/Swarlyx source branch.

## Sprint 1 — playback request identity and decoder fallback

Implemented in this branch:

- NewPipeExtractor dependency updated from v0.27.1 to v0.27.2.
- A shared `HttpRequestHeaderPolicy` supplies consistent YouTube User-Agent, Referer and Origin defaults.
- NewPipe downloader preserves provider-supplied headers and adds defaults only when the provider omitted them.
- Media3 uses the same header policy and honors a per-stream User-Agent when one is supplied.
- Media3's `DefaultRenderersFactory` enables decoder fallback.
- Unit tests cover defaults, case-insensitive provider overrides, cookie preservation and invalid blank headers.

## Safety and reliability boundaries

The extraction cascade is intended for media that is publicly accessible through ordinary, permitted requests. The project will not implement account/session theft, CAPTCHA or anti-bot challenge circumvention, access-control bypass, private/member-only/age-restricted content workarounds, or proxy rotation intended to evade platform restrictions. Any optional provider must honor the same boundaries and must not silently change the user's network route.

A provider result is not considered playable merely because it contains a URL. Later sprints must validate scheme, media identity, response status where appropriate, MIME/codec compatibility, and bounded expiry/retry behavior. Secrets and signed media URLs must remain in memory and must not be written to diagnostics or durable playback checkpoints.

## Remaining blueprint work

- Sprint 2 (in progress): audited the existing `YtDlpFallbackProvider` wired through `youtubedl-android`; it is the actual secondary tier and already maps direct audio/video formats, headers and paired DASH renditions into the shared stream model. Runtime initialization is now process-scoped, returned media/thumbnail/page URLs are parsed as real HTTP(S) URLs, and fallback diagnostics redact signed URLs, tokens, authorization and cookie values. Unit tests cover diagnostic redaction. Remaining Sprint 2 verification: physical-device native ABI/runtime initialization, real permitted public-media extraction, request-header parity and cancellation behavior. The PDF's proposed Chaquopy + Deno runtime is not being duplicated alongside the existing yt-dlp runtime; any runtime migration needs a reproducible, licensed ARM64 artifact and a measured device test first.
- Sprint 3 (implementation hardening): the existing recovery path performs one fresh extraction and at most two alternate-rendition attempts, preserving position and play intent. The long-lived Media3 listener reads current callbacks via Compose's `rememberUpdatedState`; the periodic progress saver and disposal checkpoint use the same latest-callback pattern. CI passed through commit `d2c96ae`. Physical-device tests remain required for expired URLs, transient failures, rapid video switching, audio-only recovery, and resume position.
- Sprint 4 (UMP framing prototype): added `UmpFrameReader`, an isolated incremental parser for UMP's custom type/length/payload framing. It supports split headers/payloads, multiple parts per chunk, unknown part preservation, zero-length payloads, explicit end-of-response truncation checks, reset, and configurable payload/buffer limits. Unit fixtures cover 1–5 byte integer framing and malformed/truncated input. This is framing only: it does not decode MediaHeader protobufs, interpret SABR directives, construct requests, or produce playable media. The implementation was cross-checked against the MIT-licensed LuanRT/googlevideo UmpReader/UmpWriter source and public API docs; protocol behavior is pinned in tests rather than inferred from protobuf varints.
- Sprint 4 (protocol investigation): SABR is stateful request/response streaming, not a normal media URL. UMP is a framed stream of typed parts; a real integration must preserve session state, parse media headers and payloads, honor server-directed redirects/backoff/context updates, and assemble discontinuous audio/video segments. SABR media may be delivered together and is not directly consumable as a normal Media3 HTTP resource. A separate adapter/segment source is therefore required; a URL rewrite or generic byte-stream DataSource is not sufficient. Start with a version-pinned, permissively licensed reference implementation and recorded, non-secret fixtures; validate framing, truncation, unknown parts, cancellation, seeking and segment continuity before connecting it to playback. Do not implement or claim support for attestation bypass, token minting, protected-stream workarounds, or access-control circumvention.
- Sprint 4 decision gate: first prototype UMP framing and fixture-driven parsing as an isolated module with strict size limits and bounded memory. Only after parser tests pass should the team design a Media3 `MediaSource`/chunk adapter. Keep standard progressive, DASH and HLS playback as the fallback path.
- Sprint 5: audit existing SponsorBlock/DeArrow/RYD coverage and add only missing, tested features. Downloads require a separate legal/licensing and user-consent review.
- Sprint 6: incremental Compose/Swarlyx UX work, retaining existing navigation, player service, accessibility and state restoration.

## Verification

GitHub Actions is the authoritative build gate for this branch. The required checks are source/security checks, unit tests, lint, debug APK assembly, unsigned release APK assembly and APK inventory. A green workflow does not replace physical-device playback tests across codecs, network handoffs, background playback, subtitles and database migrations.


## Sprint 4 — typed UMP metadata foundation

The isolated core SABR module now includes a UMP part-ID lookup and bounded protobuf decoders for the current MediaHeader schema (fields 1–18) and FormatInitializationMetadata schema (fields 1–12). Nested FormatId and Range values are decoded using the current `misc/common.proto` field definitions; MediaHeader field 13 is treated as a nested FormatId message, not a scalar. Nested TimeRange values are decoded into bounded start-tick, duration-tick and timescale metadata; FormatStream bytes remain opaque for later dedicated work. MEDIA_END envelope decoding reads its unsigned header ID and preserves any trailing bytes. Tests cover nested messages, unknown-field skipping, malformed/truncated input, UTF-8 validation and payload limits.

The framing layer and protobuf payload layer remain separate. This work does not implement SABR session negotiation, request construction, token acquisition, redirects, media assembly, seeking or Media3 delivery. Normal playback is not routed through this module.

Protocol references checked 2026-12-27:
- LuanRT/googlevideo (MIT): https://github.com/LuanRT/googlevideo — current ump_part_id.proto and media_header.proto schemas were used to verify identifiers and field numbers/types; no implementation source was copied.
- chadacious/sabr-exoplayer (MIT): https://github.com/chadacious/sabr-exoplayer — reviewed as a Kotlin/Media3 comparison only. Its MediaHeader schema uses older/different field names and omits later fields, so the current upstream schema above is the basis here.


## Sprint 4 — bounded large-chunk UMP ingestion

Updated `UmpFrameReader.feed` to consume caller-provided chunks incrementally. The configured buffer now limits retained incomplete frame data rather than imposing an unrelated maximum on the size of a network read. Complete frames are drained between bounded copies, while an incomplete frame remains subject to the per-part and buffer limits. Tests cover a single input chunk containing many frames and a large chunk arriving while a prior frame is incomplete.

## Sprint 4 — typed UMP dispatch integration

Added `UmpProtocolDecoder` as the narrow boundary between the network framing reader and typed metadata decoders. It dispatches MEDIA_HEADER, MEDIA_END and FORMAT_INITIALIZATION_METADATA to their bounded decoders. MEDIA payloads, other recognized control parts and unknown IDs remain opaque and are copied before being returned. Malformed payloads for known metadata parts fail explicitly rather than being silently reclassified as unknown.

This is a metadata dispatch layer only. It does not associate media bytes with header IDs, interpret control directives, manage a SABR session, construct requests, perform seeking, or expose a Media3 source. The SABR module now depends on the network module for the shared UMP frame type.

## Sprint 4 — MEDIA_END and format initialization metadata

Added bounded decoders for UMP MEDIA_END and FORMAT_INITIALIZATION_METADATA (part ID 42). MEDIA_END exposes the unsigned header ID and preserves trailing bytes. Format initialization metadata decodes the upstream video/format identifiers, timing, MIME type, byte ranges, clip ID and opaque format-stream bytes. The shared FormatId message is decoded as a nested protobuf, and Range messages retain both legacy and current range fields. MediaHeader field 13 was corrected to decode the same nested FormatId schema rather than a scalar.

Validation remains metadata-only. FormatStream, TimeRange, media bytes, SABR directives, session/request state, redirects, context updates and Media3 delivery are not implemented by these decoders.

Schema references checked 2026-12-27:
- LuanRT/googlevideo (MIT): https://github.com/LuanRT/googlevideo — `format_initialization_metadata.proto`, `media_header.proto`, `ump_part_id.proto` and `misc/common.proto`.
- LuanRT/googlevideo README / JSR API examples document MEDIA and MEDIA_END payload association through the first header-ID byte: https://jsr.io/@luanrt/googlevideo.


## Sprint 4 — typed TimeRange metadata

Added a bounded decoder for the upstream `video_streaming.TimeRange` protobuf and connected it to MediaHeader field 15. The decoder exposes start ticks, duration ticks and timescale, retains the original encoded field bytes for compatibility/inspection, skips supported unknown protobuf wire types, and rejects malformed, truncated, oversized or out-of-range values. Tests cover all known fields, unknown fields, duplicate values and invalid input. This remains metadata parsing only; it does not schedule segments or convert ticks into playback timestamps.


## Sprint 4 — typed SABR context-update metadata

Added a bounded decoder for the upstream `SabrContextUpdate` protobuf (UMP part ID 57). It exposes the numeric type, scope, default-send flag and write policy while copying the opaque value bytes. Unknown fields are skipped only for supported protobuf wire types; malformed tags, truncated values, invalid boolean encodings, out-of-range integers and oversized payloads are rejected. The UMP dispatcher now returns a typed context-update result. Scope and policy remain numeric so newer enum values are preserved rather than mislabelled.

This is metadata decoding only. The opaque context value is not interpreted, persisted, logged, transmitted, or applied to a live SABR session. No request/session behavior or access-control logic is implemented.

Schema reference checked 2026-12-27: LuanRT/googlevideo, `protos/generated/video_streaming/sabr_context_update.ts` and `docs/api/exports/protos/enumerations/UMPPartId.md` (MIT-licensed upstream project): https://github.com/LuanRT/googlevideo.


## Sprint 4 — typed SABR error metadata

Added a bounded decoder for the upstream `SabrError` protobuf (UMP part ID 44). It exposes the optional error type and signed int32 code, validates UTF-8, rejects malformed/truncated/oversized values, and skips supported unknown protobuf wire types. The UMP dispatcher now returns a typed error metadata result. Error type text is untrusted input and must not be logged verbatim; this decoder does not trigger retries, redirects, session changes, or user-facing error mapping.

Schema reference checked 2026-12-27: LuanRT/googlevideo, `protos/generated/video_streaming/sabr_error.ts` and UMP part ID definitions (MIT-licensed upstream project): https://github.com/LuanRT/googlevideo.


## Sprint 4 — typed SABR redirect metadata

Added a bounded decoder for the upstream `SabrRedirect` protobuf (UMP part ID 43). It decodes the URL string with strict UTF-8 validation, enforces payload and URL length limits, and accepts only absolute HTTP(S) URIs with a valid host and no embedded user-info. The UMP dispatcher returns a typed redirect metadata result. The URL is preserved as untrusted metadata; this stage does not follow redirects, change the active endpoint, forward credentials, or log signed query values.

Schema reference checked 2026-12-27: LuanRT/googlevideo, `protos/generated/video_streaming/sabr_redirect.ts` and `ump_part_id.ts` (MIT-licensed upstream project): https://github.com/LuanRT/googlevideo.


## Sprint 4 — typed NextRequestPolicy metadata

Added a bounded decoder for the upstream `video_streaming.NextRequestPolicy` protobuf (UMP part ID 35). It decodes the six readahead/backoff timing values, opaque playback-cookie bytes, video ID and initial-SABR-request flag. The decoder enforces the overall payload limit, individual cookie/video-ID limits, strict UTF-8, valid boolean encodings, non-negative int32 timing values, supported unknown-field wire types and truncation checks. The UMP dispatcher now returns a typed NextRequestPolicy result.

The playback cookie remains opaque sensitive session data: this stage does not log, persist, forward, or apply it. Timing values and the initial-request flag are metadata only; no scheduling, request construction, session negotiation, or redirect behavior is implemented.

Schema reference checked 2026-12-27: LuanRT/googlevideo, `protos/generated/video_streaming/next_request_policy.ts` and `protos/generated/video_streaming/ump_part_id.ts` (MIT-licensed upstream project): https://github.com/LuanRT/googlevideo.


## Sprint 4 — typed RequestCancellationPolicy metadata

Added a bounded decoder for the upstream `video_streaming.RequestCancellationPolicy` protobuf (UMP part ID 53). It exposes the policy enforcement interval, repeated policy items (retaining the two currently unnamed upstream int32 fields without guessing their meaning), each item's minimum readahead value, and the no-data timeout. The decoder bounds the total payload, each nested item and the number of repeated items; it validates wire types, rejects negative timing values and malformed/truncated input, and skips only supported unknown protobuf wire types. The UMP dispatcher now returns a typed cancellation-policy metadata result.

This stage does not cancel requests, alter playback, or apply server timing directives. It only decodes and exposes metadata; the unknown item fields remain neutrally named pending authoritative schema semantics.

Schema reference checked 2026-12-27: LuanRT/googlevideo, `protos/generated/video_streaming/request_cancellation_policy.ts` and `protos/generated/video_streaming/ump_part_id.ts` (MIT-licensed upstream project): https://github.com/LuanRT/googlevideo.


## Sprint 4 — playback-start and cached-format metadata

Added bounded protobuf decoders for upstream `PlaybackStartPolicy` (UMP part 47) and `AllowedCachedFormats` (UMP part 48). Playback-start metadata exposes start/resume minimum-readahead policies, optional video ID and start/resume timeouts; nested policies are size-limited and timing/bandwidth values are validated as non-negative int32 values. Allowed-cached-formats decodes repeated nested FormatId messages using the already-verified shared FormatId schema, with limits on payload size, nested entry size and entry count. Both parts are now dispatched as typed metadata. No request scheduling, cache lookup, format selection, session mutation or playback behavior is connected to these values.

Schema references checked 2026-12-27: MIT-licensed LuanRT/googlevideo, `playback_start_policy.ts`, `allowed_cached_formats.ts`, `ump_part_id.ts`, and the corresponding protobuf definitions: https://github.com/LuanRT/googlevideo.


## Sprint 4 — format-selection metadata

Added bounded protobuf decoders for upstream `FormatSelectionConfig` (UMP part 37) and `SelectableFormats` (UMP part 51), with typed dispatcher results and unit fixtures. FormatSelectionConfig supports both packed and unpacked repeated int32 itags, optional video ID and resolution. SelectableFormats decodes video/audio FormatId lists and the video/audio/caption/restricted wrapper lists, preserving wrappers whose optional FormatId is absent. Payloads, nested messages, UTF-8 identifiers and repeated-list counts are bounded; malformed wire types, truncated values and unsupported wire types are rejected. These values remain descriptive metadata only: no format is automatically selected, requested, cached or played.

Schema references checked 2026-12-27: MIT-licensed LuanRT/googlevideo generated schemas `format_selection_config.ts`, `selectable_formats.ts`, `ump_part_id.ts`, and shared `misc/common.ts`: https://github.com/LuanRT/googlevideo.

### Onesie prefetch rejection schema status

UMP part ID 54 (`ONESIE_PREFETCH_REJECTION`) is present in the upstream part-ID enum, but the current upstream generated video-streaming schema tree does not expose a corresponding message definition. It therefore remains opaque in the dispatcher. No field layout or rejection semantics are guessed, and no prefetch behavior is changed.


## Sprint 4 — request identity and policy metadata

Added bounded, metadata-only decoders for upstream `RequestIdentifier` (UMP part 52), `StreamProtectionStatus` (part 58), and `SabrContextSendingPolicy` (part 59). RequestIdentifier validates its optional UTF-8 token and size limits; the token is sensitive and must not be logged or persisted. StreamProtectionStatus preserves its optional numeric status and retry-count fields without applying retry behavior. SabrContextSendingPolicy supports packed and unpacked repeated int32 policy lists, with per-list entry and payload limits; values remain numeric and are not applied to a session. All three parts are dispatched to typed results, with fixtures for valid, empty, unknown-field, malformed and oversized payloads.

Schema references checked 2026-12-27: MIT-licensed LuanRT/googlevideo `protos/video_streaming/request_identifier.proto`, `stream_protection_status.proto`, `sabr_context_sending_policy.proto`, and `ump_part_id.proto`: https://github.com/LuanRT/googlevideo.

These decoders do not acquire tokens, change stream protection, schedule retries, or apply context policies. The parts remain descriptive metadata only.


## Sprint 4 — prewarm and snackbar metadata

Added bounded, metadata-only decoders for the upstream `PrewarmConnection` message (UMP part 65) and `SnackbarMessage` message (UMP part 67). PrewarmConnection validates strict UTF-8 and accepts only absolute HTTP(S) URLs with a valid host and no user-info; its URL is not fetched or followed. SnackbarMessage exposes its optional numeric ID without inventing user-facing text or behavior. Both parts now dispatch to typed results with unit tests for valid, empty, malformed, oversized and unknown-field payloads.

Schema references checked 2026-12-27: MIT-licensed LuanRT/googlevideo, `protos/video_streaming/prewarm_connection.proto`, `snackbar_message.proto`, `ump_part_id.proto`, and corresponding generated TypeScript definitions: https://github.com/LuanRT/googlevideo.

The decoder inventory remains intentionally incomplete: UMP IDs 33, 34, 36, 38, 46, 49, 50, 54–56, 60–66 (except 65), and 68–72 remain opaque unless an authoritative message schema and part-payload mapping are available. In particular, IDs 36/38 and bandwidth-sampling hints have no corresponding message schemas in the inspected upstream video-streaming proto tree. No field layouts or operational behavior are guessed.


### Additional UMP schema audit — intentionally opaque parts
A follow-up audit of the upstream `protos/video_streaming` tree found schemas for `ReloadPlaybackContext` (part ID 46 by the upstream part-ID enum) and `CuepointList` (part ID 69). They remain opaque in this client for now: the reload context contains a playback token, and the cuepoint structure carries ad-related event/prefetch metadata. Decoding either without an explicit secure token-handling or legitimate ad/monetization integration design would add risk without advancing the current playback-reliability scope. No token is exposed, stored or logged, and no ad/cuepoint skipping behavior is implemented. Parts 36 and 38 still have no matching message schemas in the inspected upstream video-streaming proto tree; other unimplemented IDs remain opaque until both an authoritative payload schema and part mapping are verified.
