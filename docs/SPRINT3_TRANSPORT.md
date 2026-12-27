# Sprint 3 transport integration

The playback service prefers Media3 Cronet for upstream requests, with QUIC enabled so HTTP/3 can be negotiated when the server and network support it. If Cronet engine construction fails, the service falls back to Media3 DefaultHttpDataSource.

A single 512 MiB LRU SimpleCache is owned by the playback service. Cache keys are SHA-256 digests of host/path plus a representation allowlist (itag, mime, source, content length, duration, last-modified); signed URL query values are excluded. Requests carrying Cookie, Authorization, or Proxy-Authorization headers bypass caching.

This integration does not prove HTTP/3 was negotiated on a particular device/network. Real playback, protocol negotiation, cache eviction, and process lifecycle still require device validation. The app's existing refresh/alternate-rendition recovery callback remains bounded; extending recovery to service-only/background surfaces remains outstanding.


## Service-owned stream recovery

The playback service now owns bounded recovery instead of relying on a composable listener. The canonical watch URL and preferred rendition height travel as transient MediaItem metadata. On recoverable HTTP/network failure, the service performs one fresh extraction, then up to two alternate-rendition attempts. It preserves playhead, play/pause intent, paired audio, request headers, MIME type and caption configurations. A generation token prevents stale extraction from replacing newer media. Only canonical media identity is checkpointed; signed stream URLs and request headers remain transient. Recovery requires a canonical source URL, so legacy/direct stream launches without one retain manual retry behavior.

Code integration is not physical-device validation. Validate expired 403/410 URLs, transient network/5xx failures, background recovery, audio-only, paired DASH audio, rapid track changes and intentional pause before accepting Sprint 3.

Adaptive paired streams are installed through Media3's MIME-aware DefaultMediaSourceFactory rather than forcing every recovered audio/video resource through ProgressiveMediaSource. The audio MIME type is carried in the transient playback recipe, and fallback selection remaps the previous quality against refreshed results instead of assuming provider ordering is stable.
