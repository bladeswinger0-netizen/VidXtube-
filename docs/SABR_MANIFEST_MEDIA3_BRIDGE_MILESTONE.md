# SABR manifest and Media3 metadata bridge

Status: metadata bridge implemented; no SABR network playback claim.

## Included
- Secure, size-bounded DASH MPD parsing with DOCTYPE and external-entity protections.
- Decodes the `urn:youtube:sabr` SupplementalProperty Base64 JSON payload and extracts a bounded, deduplicated format catalog.
- Validates the ephemeral streaming endpoint as HTTPS with a host and without userinfo/fragments. Endpoint and UStreamer configuration are memory-only and redacted from the descriptor string representation.
- Detects proof-of-origin token presence without retaining or logging the token.
- Recognizes only `sabr://video` and `sabr://audio` BaseURL forms; direct media URLs are not treated as SABR.
- Maps format metadata through an Android-independent validated spec before constructing Media3 `Format` values.
- Indexes segment timing only from actual MEDIA_HEADER metadata; exact-format seek lookup never invents segment durations or segment numbers.

## Boundaries
No MediaSource, MediaPeriod, SampleStream, ChunkSource, HTTP client, token provider, request scheduler, or UMP network loop is introduced here. Endpoint and UStreamer configuration alone do not make playback work. Progressive/HLS remain the production route.

The MIT reference `chadacious/sabr-exoplayer` was inspected for manifest payload conventions. Its Media3 1.4.1 implementation was not copied into VidXtube's Media3 1.11.1 app.

## Tests
Covers safe endpoint validation, token redaction, malformed supplemental payloads, XML entity rejection, size limits, Android-independent audio/video format projection, observed segment indexing, exact-format seek lookup, and index capacity/reset. The final `Format.Builder` conversion is compiled in the Android library; its constructor invokes Android framework `TextUtils`, so it is not executed by the plain local-JVM unit-test runner.
