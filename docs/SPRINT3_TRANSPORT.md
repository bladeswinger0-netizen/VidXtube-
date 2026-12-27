# Sprint 3 transport integration

The playback service prefers Media3 Cronet for upstream requests, with QUIC enabled so HTTP/3 can be negotiated when the server and network support it. If Cronet engine construction fails, the service falls back to Media3 DefaultHttpDataSource.

A single 512 MiB LRU SimpleCache is owned by the playback service. Cache keys are SHA-256 digests of host/path plus a representation allowlist (itag, mime, source, content length, duration, last-modified); signed URL query values are excluded. Requests carrying Cookie, Authorization, or Proxy-Authorization headers bypass caching.

This integration does not prove HTTP/3 was negotiated on a particular device/network. Real playback, protocol negotiation, cache eviction, and process lifecycle still require device validation. The app's existing refresh/alternate-rendition recovery callback remains bounded; extending recovery to service-only/background surfaces remains outstanding.
