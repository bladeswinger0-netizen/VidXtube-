# VidXtube 0.2.0 Power Upgrade — Integration Report

## Integration strategy

The supplied `VidXtube-0.2.0-Power-Upgrade.zip` is a parallel project rewrite, not a patch against the current working base. Its own `UPGRADE_0.2.0.md` states that it was authored without an Android SDK and was never compiled.

The merge therefore preserves the working base and ports isolated improvements where they do not destabilize established APIs.

## Integrated

### SponsorBlock exact-video filtering

The SponsorBlock hash-prefix endpoint returns records for multiple videos sharing a four-character SHA-256 prefix. The original base treated each top-level response object as a segment and did not verify `videoID`.

The integration now:
- validates the requested video ID;
- requests only supported skip categories and the `skip` action;
- filters each response record by exact `videoID`;
- ignores non-skip actions, malformed arrays, non-finite timestamps and invalid ranges;
- sorts segments by start time;
- preserves coroutine cancellation rather than converting it into a normal error;
- retains the existing `sponsorSegments(videoId)` call shape used by the app.

### DeArrow title cleanup

The title lookup now rejects original-title records and strips DeArrow's leading `>` formatting marker.

### Regression tests

Added tests for cross-video response filtering, non-skip action rejection, invalid ranges, ordering and title cleanup.

## Deliberately not overlaid

The following 0.2.0 files replace core APIs or duplicate stronger implementations in the current base, so copying them would be unsafe:

- `MainActivity.kt`, watch UI and player service: the base already has a service-owned Media3 player, controller attachment, PiP wiring, queue, history/resume, playlist support, captions and recommendation integration.
- `VideoModels.kt`, `VideoExtractionRepository.kt`, `NewPipeProvider.kt`: the base already carries richer stream metadata, combined/progressive and paired DASH formats, captions, related videos, and an alternate yt-dlp provider.
- Room entities/DAO/database: the base has explicit migrations 1→2→3 and persisted queue/history/playlists. The 0.2.0 database rewrite is not a migration.
- `PlaybackHub`, `MediaSources`, `StreamSelector` and replacement service: these are tied to the alternate player architecture.
- Replacement app UI/settings/download/subscription files: these need end-to-end wiring and compatibility review rather than blind file addition.
- Global proxy configuration: it changes process-wide networking policy and needs a user-facing settings/persistence design plus media/NewPipe/yt-dlp integration tests before enabling.

## Validation boundary

This archive can be checked for source structure, Kotlin syntax, and ZIP integrity here. Android Gradle compilation, unit tests, lint, APK assembly, installation and real network/device playback must still be run in the user's Termux environment. No runtime success is claimed by this report.
