# SABR session context state milestone

## Scope

Implements the bounded in-memory retention and request-selection rules for:
- `SabrContextUpdate` (UMP part 57)
- `SabrContextSendingPolicy` (UMP part 59)

Field and enum definitions were checked against upstream:
- `protos/video_streaming/sabr_context_update.proto`
- `protos/video_streaming/sabr_context_sending_policy.proto`
- `src/core/SabrStream.ts` context update and request-body construction paths

## Behavior

- Requires a context type and non-empty opaque value; incomplete updates are ignored.
- `KEEP_EXISTING` does not overwrite an existing type; unspecified/overwrite replaces it.
- `send_by_default` activates a context type.
- Sending policy starts types, stops types, then discards stored values in that order.
- Request snapshots separate active context values from IDs that are currently unsent.
- Context bytes are copied on ingress and egress.
- Bounds: 128 context types, 256 KiB per value, 1 MiB aggregate values, 1,024 policy IDs.

## Security boundary

Context payloads are opaque. This store does not interpret scope-specific content, persist values, log bytes, mint credentials, or handle PO tokens/playback cookies. The request encoder from the previous milestone intentionally does not serialize session context yet. Integration into the full request/session lifecycle remains a later step after the session API and credential boundaries are reviewed.

## Verification

Unit tests cover overwrite/keep-existing behavior, default activation, start/stop/discard order, defensive copying, clear/reset and resource limits. GitHub Actions must pass before this milestone is considered verified. This is not native SABR playback.
