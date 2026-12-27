# SABR response-to-request context milestone

This milestone connects the bounded UMP response decoder to verified SABR session-context rules and request fields.

## Implemented

- `SabrUmpResponseProcessor` consumes UMP part 57 (`SabrContextUpdate`) and part 59 (`SabrContextSendingPolicy`) in stream order.
- Context values remain opaque in-memory bytes. The store enforces count, per-value, aggregate, and policy-list limits and returns defensive snapshots.
- Start, stop, and discard lists are applied in upstream order. Discard removes the stored value but does not clear the active-type marker; this matches the upstream `SabrStream` implementation.
- The processor exposes `snapshotForNextRequest()`; reset clears parser, segment, and context state.
- `SabrPlaybackRequestEncoder` supports verified `StreamerContext.sabr_contexts` field 5 and `unsent_sabr_contexts` field 6. Each nested context uses `type` field 1 and opaque `value` field 2.
- Snapshot bounds are checked before request encoding.
- Regression coverage includes start/stop ordering, discard/re-add semantics, defensive snapshots, reset, exact byte handling, and oversized request-context rejection.

## Protocol basis

Verified against upstream `streamer_context.proto`, `sabr_context_update.proto`, and `sabr_context_sending_policy.proto` in [LuanRT/googlevideo](https://github.com/LuanRT/googlevideo).

## Explicit non-goals

No HTTP scheduling, cancellation, retries, redirects, playback-cookie forwarding, proof-of-origin token handling, ad/cuepoint behavior, or Media3 integration. `NextRequestPolicy.playbackCookie` remains excluded from request encoding and must never be logged or persisted. Callers must explicitly pass the returned context snapshot to the next request model.
