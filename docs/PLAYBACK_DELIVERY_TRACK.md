# Playback delivery track

Updated: 2026-12-28

## Release-path decision

VidXtube's supported playback route is NewPipe extraction with the embedded yt-dlp
fallback, feeding Media3 progressive, DASH, and HLS sources. SABR remains an
experimental, isolated subsystem and is not a release blocker.

Do not fetch an additional DASH MPD merely to inspect SABR metadata during every
ordinary extraction. Re-enable that discovery only when a supported token provider,
player-response reload adapter, and production Media3 SABR source are integrated
and covered by public-video Android playback tests.

## Playback recovery rules

- A recoverable playback failure gets a bounded fresh extraction for the same
  canonical media item and restores the last known position and play intent.
- Audio-only playback must use the repository's audio-only resolution policy so
  the fallback provider is tried when the primary provider succeeds but exposes
  no genuine audio-only rendition.
- Provider ordering is not stable; recovery reselects by requested quality and
  then applies the bounded fallback-quality policy.
- Cancellation and stale recovery generations must not replace a newer item.
- Signed media URLs and request headers remain in memory; durable checkpoints
  store only the canonical media ID and playback position/state.

## Exit criteria before enabling SABR

1. A documented, supported Android proof-token acquisition path with expiry and
   invalidation semantics.
2. A real /player reload adapter tied to the active video and session.
3. A production Media3 source/period scheduler for audio/video segments, seeking,
   and multiple request rounds.
4. Public-video device tests covering start, seek, quality changes, audio/video
   synchronization, cancellation, and token expiry.

A green unit/CI run or a compiled upstream API contract is not evidence that
SABR playback works on a device.
