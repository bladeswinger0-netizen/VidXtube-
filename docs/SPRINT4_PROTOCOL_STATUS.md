# Sprint 4 — SABR protocol integration status

## Implemented foundation

- Bounded UMP framing, protobuf subset decoding and request encoding.
- Incremental response pumping, transport cancellation/generation isolation and segment assembly.
- Session context, request-policy, format-initialization and segment-index stores.
- Optional Proof-of-Origin token bytes are encoded into verified StreamerContext field 2. SabrPoTokenProvider defines the boundary for a real token minter; it does not pretend to mint tokens itself.

## Batch 1 integration (in progress)

- NewPipe's real DASH MPD URL is inspected by a bounded, best-effort metadata extractor. It accepts HTTPS `googlevideo.com` hosts only, rejects non-standard ports and URL credentials/fragments, disables HTTP and HTTPS redirects for the manifest request, caps the manifest at 2 MiB, parses the SABR supplemental property through the hardened parser, and never blocks ordinary DASH/HLS/progressive playback when SABR metadata is absent.
- The resolved-video model carries an ephemeral SABR descriptor. Its endpoint and streamer configuration are redacted from string rendering and are not persisted.
- The initial UMP coordinator validates video ID and selected audio/video itags, builds the verified protobuf request, includes only context snapshots, and delegates to the redirect-disabled cancellable transport.
- When metadata indicates proof-token material is needed, the coordinator requires an injected supported provider. Missing provider/token fails closed; no dummy token is generated.
- The upstream PipePipeExtractor fork was not imported because its current initialization path globally trusts all TLS certificates/hostnames.
- The initial extractor/session integration passed GitHub Android CI. This is build evidence, not device playback evidence.
- UMP part 46 has a bounded decoder and an injected ordinary /player reloader contract with a two-attempt cap. The actual reload adapter is not wired.
- The response pump can hand completed segments directly to bounded per-track pipes. The streaming session owns its producer coroutine and cancels the pipes and producer when closed.

## Batch 2 policy work

- Added a deterministic evaluator for the documented NextRequestPolicy fields: explicit initial-request suppression, backoff, audio/video target readahead and maximum request interval.
- The evaluator requires measured timeline readahead. Missing measurements are not treated as zero, and it performs no network I/O.
- Added a no-data timeout decision using only the documented timeout field. Unknown cancellation-policy item fields remain uninterpreted.
- Tests cover initial request handling, backoff precedence, independent audio/video readahead, maximum interval, missing observations and no-data timeout boundaries.
- This is the policy decision layer, not yet the sequential round scheduler. No policy is claimed to be active in Media3 until the scheduler calls it.

## Still required before Sprint 4 is complete

1. A working, supported BotGuard/PoToken minting implementation and refresh lifecycle.
2. Wire and test a supported /player reloader that sends the decoded reloadPlaybackContext token and returns fresh streaming URL, streamer config and format inventory.
3. Onesie prewarming request construction, crypto/config handling and response parsing.
4. A production Media3 MediaSource/MediaPeriod scheduler that performs sequential SABR rounds, coordinates independent audio/video DataSources, handles initialization/media ordering, seek and server scheduling policies.
5. Real public-video sample playback on Android, including seek, quality changes, audio/video synchronization and expired-token recovery.

A bounded segment pipe, callback-based response pump, transport handoff, per-track DataSources and policy evaluator are lower-level building blocks. They do not constitute the complete scheduler or playable MediaSource. No SABR sample playback is claimed complete.


## Response-part video identity binding

- The incremental UMP processor can now be constructed with the active 11-character video ID.
- When supplied, any video ID carried by MEDIA_HEADER or FORMAT_INITIALIZATION_METADATA must match that active item before segment or initialization state is accepted.
- Parts that omit the optional video ID remain compatible; mismatched IDs fail closed. The default remains unbound for protocol-only tests and callers that have not yet established playback identity.
- Regression tests cover matching identity, cross-video MEDIA_HEADER and initialization metadata, and malformed active IDs.
- This is a session-integrity guard, not a token provider, player-response reloader, Media3 scheduler, or proof of playable SABR streams.
