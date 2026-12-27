# SABR player-reload validation milestone

Date: 2026-12-27

## Scope

The existing coordinator already decodes UMP part 46 and exposes a bounded, injected `SabrPlayerResponseReloader` interface. There is not yet a concrete supported Android `/player` request adapter. This change does not pretend otherwise.

## Implemented

The coordinator now validates every `SabrReloadMaterial` returned by an injected reloader before replacing the active metadata:

- HTTPS only, no user-info or fragments, and host restricted to `googlevideo.com` or its subdomains.
- A non-empty bounded format inventory.
- Selected audio itag must exist and actually be audio; selected video itag, when present, must exist and actually be video.
- Audio/video itags must be positive and distinct.
- Optional streamer config must be valid Base64 and within encoded and decoded byte limits.
- Adapter output repeats the 11-character video ID; it must exactly match the active playback ID before any metadata is accepted.
- Validation occurs before the refreshed metadata can be used for another SABR request.

Regression tests cover valid material, cross-video and malformed video identity, endpoint attacks, wrong/missing formats, malformed config, and oversized config.

## Still not implemented

- A concrete, supported `/player` adapter that constructs the correct request and consumes `reloadPlaybackContext`.
- Session-scoped visitor data / legitimate PoToken refresh and expiry semantics.
- Conversion from the refreshed InnerTubeX player response into the SABR metadata model.
- A Media3 `MediaSource` / `MediaPeriod` scheduler and Android device playback validation.

SABR remains fail-closed for sessions requiring a token when no supported provider is available. Normal DASH/HLS/progressive playback is unaffected.


## Next-request policy identity guard

The coordinator now checks an optional server-supplied next-request video ID against the active 11-character playback ID before scheduling another SABR request. A mismatched or malformed identity fails closed instead of allowing session policy from another video to influence the active stream. Regression tests cover absent, matching, mismatched, and malformed identities.
