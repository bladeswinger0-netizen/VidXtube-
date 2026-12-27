# SABR session policy metadata milestone

## Implemented

- UMP part 35 (NextRequestPolicy) is consumed and retained as a typed session snapshot.
- UMP part 53 (RequestCancellationPolicy) is retained with enforcement interval, no-data timeout, and item thresholds. Upstream-unknown fields keep neutral names.
- Policy snapshots are exposed alongside context snapshots and cleared on processor reset.
- The store validates directly constructed metadata and bounds video-ID bytes and cancellation item count.

## Sensitive-state boundary

NextRequestPolicy.playbackCookie is discarded at the session-store boundary. It is not present in snapshots, persisted, logged, or added to the protobuf request encoder. Cookie/session transport requires a separately reviewed authenticated request contract.

## Deliberate non-goals

This milestone only retains metadata. It does not schedule requests, apply backoff, enforce readahead, cancel HTTP calls, retry requests, or infer meanings for upstream-unknown cancellation fields. Those actions require a request registry, clock/lifecycle contract, and deterministic integration fixtures. It also does not follow redirects, mint tokens, skip ads, or connect SABR media to Media3.

## Protocol basis

Field numbers and meanings are based on upstream googlevideo schemas: next_request_policy.proto and request_cancellation_policy.proto. This is a protocol/session foundation, not native SABR playback.
