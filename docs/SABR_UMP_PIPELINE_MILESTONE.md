# UMP framing and SABR media assembly milestone

## Delivered

- `:core:network` now has `UmpPartWriter`, the inverse outer-frame encoder for the existing `UmpFrameReader`. It implements UMP's custom compact 1–5 byte integer encoding and enforces per-part and aggregate output limits.
- `:core:sabr` now has `SabrSegmentCollector`, which correlates MEDIA_HEADER, MEDIA and MEDIA_END parts by the one-byte header ID. It supports interleaved segments and preserves the assembled bytes exactly.
- `SabrUmpResponseProcessor` joins arbitrary response chunks, uses the existing incremental frame reader, dispatches known metadata, emits completed segments and retains non-media control parts for a future session coordinator.
- EOF checks reject truncated UMP frames and incomplete media segments. All mutable processing entry points are synchronized and resettable.

## Default resource budgets

| Boundary | Default |
|---|---:|
| Incoming UMP part | 8 MiB |
| One assembled media segment | 16 MiB |
| Aggregate buffered media | 32 MiB |
| Concurrent active segments | 32 |
| Outbound encoded UMP message | 32 MiB |

Callers can lower these limits for constrained devices. The collector refuses an over-budget append before copying bytes into its segment buffer.

## Protocol notes

UMP framing integers are not protobuf varints. The outer frame is a compact type integer, compact payload-length integer, then raw payload bytes. MEDIA payloads carry the header ID as their first byte; the remaining bytes are segment data. MEDIA_END identifies the completed header ID. The implementation follows these boundaries and does not guess additional payload fields.

The segment collector reports whether the declared segment byte length matches the assembled byte count. It does not mutate data to force a match. Media decompression, init-segment stripping, MP4/WebM indexing and adaptive track scheduling remain separate responsibilities.

## Verification added

- Writer round-trips all compact integer width boundaries, including the five-byte form and maximum supported signed integer.
- Writer tests cover multiple parts, binary payloads, chunked reads and configured limits.
- Collector tests cover interleaving, empty segments, unknown IDs, malformed IDs, active-segment limits, per-segment and aggregate memory limits, reset and EOF behavior.
- End-to-end response-processor tests feed framed UMP data in two-byte network chunks and verify byte-preserving completed media output, unknown control-part retention and truncated-response rejection.

## Explicit non-goals

This is a transport/framing and byte-assembly foundation, **not a working YouTube SABR player**. It does not:

- construct undocumented SABR request protobufs or infer a playback session from a normal stream URL;
- acquire, mint, cache or replay proof-of-origin / attestation tokens;
- solve anti-bot challenges, bypass access controls, rotate proxies or evade rate limits;
- follow redirects or apply server-supplied request/cancellation policies;
- execute Onesie prewarming or interpret opaque parts whose schema is unverified;
- decompress media, parse containers, select tracks or feed Media3.

The blueprint's requested headless challenge-solving and proxy-evasion paths are not being implemented. Sensitive token-bearing ReloadPlaybackContext and ad-related CuepointList remain opaque, and unsupported part IDs remain opaque.

## Gate before native playback

Native SABR playback must remain disabled until all of the following exist and pass review:

1. A supported extractor supplies a typed, eligible SABR descriptor containing the exact streaming endpoint, UStreamer configuration and selected format metadata.
2. The outbound request protobuf schema and required session fields are verified from an authoritative source and implemented with bounded encoding.
3. Deterministic, legally usable request/response fixtures exercise context updates, redirects, request cancellation, seeking, format initialization and segment continuity.
4. A complete Media3 source/period/chunk/data-source lifecycle is implemented with cancellation, backpressure, bounded buffering and progressive/HLS fallback.
5. Real-device playback, seeking, format switching, interruption recovery and memory behavior pass.

Until then, progressive and HLS remain the supported playback paths. A passing unit test for UMP framing or segment assembly must not be described as SABR playback support.
