# SABR HTTP transport execution milestone

Status: bounded, cancellable HTTP-to-UMP execution adapter implemented; not a playable Media3 source.

## Included
- Executes the existing protobuf POST request description with OkHttp.
- Requires automatic HTTP and HTTPS redirects to be disabled.
- Preserves the request contract content type, UMP accept type, identity encoding, and monotonic request-number URL.
- Validates 2xx status and exact UMP response MIME type before consuming the body.
- Streams response bytes incrementally into the existing UMP response processor; it does not buffer the complete network response.
- Enforces a total response-byte limit, checks declared Content-Length when present, and rejects truncated UMP frames or incomplete media segments at EOF.
- Cancels the underlying OkHttp call when the coroutine is cancelled and invalidates stale request-generation tickets.
- Does not add cookies, proof-of-origin tokens, identity spoofing, redirect auto-follow, or token persistence.

## Boundaries
This adapter is not yet called by the playback service or extraction repository. It does not mint proof-of-origin tokens, discover credentials, apply server policy directives, schedule subsequent SABR requests, or turn assembled bytes into Media3 samples. Completed segments remain opaque container bytes. Progressive and HLS playback remain the production path.

## Tests
The stream pump is tested for small-chunk incremental processing, multiple control parts, aggregate response limits, truncated EOF, and cancellation. HTTP call integration still requires device/server validation before being enabled in playback.


## Failed-response isolation

A failed or cancelled HTTP response is now aborted atomically through its request-generation ticket. Only the current ticket may clear the processor; stale callbacks cannot erase a newer request. Because a partial response may already have changed context or policy metadata, abort discards all session metadata and partial framing/media state rather than carrying an uncertain prefix into a retry. The caller must establish a fresh SABR session after an aborted transport.
