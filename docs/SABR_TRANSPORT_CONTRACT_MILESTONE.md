# SABR transport contract and request lifecycle milestone

This milestone pins the HTTP envelope and request-generation boundary using
the upstream `LuanRT/googlevideo` SABR client as a protocol reference.

## Request envelope

- HTTP method: POST.
- Request body: protobuf `VideoPlaybackAbrRequest`, not an outer UMP frame.
- `content-type`: `application/x-protobuf`.
- `accept`: `application/vnd.yt-ump`.
- `accept-encoding`: `identity`.
- Request sequence is carried in the `rn` query parameter. It is distinct
  from UMP `RequestIdentifier` (part 52).
- Existing signed query parameters are preserved; only an existing raw `rn`
  query item is replaced.
- Request bodies are size-bounded and defensively copied.

## Response and lifecycle rules

- Only 2xx responses with `application/vnd.yt-ump` are accepted.
- HTTP 3xx is never automatically followed. Endpoint changes must come through
  a separately validated and explicitly reviewed UMP redirect decision.
- A single-flight generation gate issues monotonically increasing request
  numbers and rejects stale completions after replacement or cancellation.
- The response processor exposes begin/current/complete/cancel ticket methods
  and includes transport state in its session snapshot.
- Cancellation invalidates a ticket but does not claim to cancel a socket or
  OkHttp call; a future transport adapter must bind that operation explicitly.

## Deliberate non-goals

This does not perform HTTP requests, attach cookies, forward RequestIdentifier
tokens, use playbackCookie, acquire proof-of-origin tokens, automatically
follow redirects, schedule retries, or connect SABR segments to Media3. Those
require separately verified authorization, transport ownership, and device
tests. Existing progressive/DASH/HLS playback remains the supported path.

## Reference

MIT-licensed upstream implementation: `src/core/SabrStream.ts` in
https://github.com/LuanRT/googlevideo. The request envelope, `rn` sequence,
and response media type were cross-checked against its request construction
and response validation path. No upstream implementation code was copied.
