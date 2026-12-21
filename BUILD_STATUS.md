# VidXtube consolidated source build status

## Source implementations included

- NewPipe search and watch extraction.
- Progressive combined A/V streams, NewPipe DASH video-only/audio pairing, and HLS fallback.
- Explicit audio-only variants from NewPipe and yt-dlp.
- Stream metadata includes actual available resolution, width, frame rate, bitrate, codec and MIME type when the provider exposes them.
- yt-dlp Android fallback adapter invokes the wrapper's `getInfo(YoutubeDLRequest)` API through reflection, parses returned format metadata and preserves per-format HTTP headers.
- Alternate-extractor fallback for eligible NewPipe bot-check/extractor/transport errors; explicitly private, removed, age-gated and unavailable content is not blindly retried.
- Service-owned Media3 ExoPlayer and MediaSession; Compose surfaces attach using MediaController.
- Media3 `MergingMediaSource` for paired DASH video/audio URLs, plus HLS/progressive media-source handling.
- MediaSession metadata includes title, channel and artwork URI.
- Watch curtain/mini-player, mini-player play/pause/stop, queue controls and PiP source wiring.
- NewPipe related items mapped into a watch-page recommendation section.
- Compatible NewPipe VTT/SRT/TTML subtitle tracks attached to Media3 media items for native subtitle selection.
- Room-backed queue persistence, reorder/remove/play-next and explicit database migrations 1→2→3.
- Periodic watch progress persistence and resume-position restoration.
- Saved videos, history, subscriptions, public RSS feed cache and create/add/browse/play playlist flow.
- SponsorBlock segment retrieval and service-side auto-skip while the watch surface is collapsed.
- DeArrow title lookup and Return YouTube Dislike count display.
- Bounded shared network timeouts, optional-service isolation, static source checks and Termux build verification script.
- Morphe static APK audit, raw text inventory artifacts and VidXtube feature-coverage matrix.

## Checks actually run in the packaging workspace

- `bash scripts/check_source_only.sh` — PASS.
- Standalone `kotlinc` compilation of `core/model` domain model — PASS.
- Kotlin parser scan of project sources found no syntax/parse diagnostics, but it could not type-check Android/Compose/Room/Media3/NewPipe APIs because those dependencies and Android SDK were not on the compiler classpath. This is **not** a Gradle build.
- Archive integrity will be checked after final ZIP creation.

## Not verified here

- No Android SDK or Gradle executable is available in this workspace. Android Gradle compilation, Gradle unit tests, lint, APK assembly, installation and device playback have **not** been verified.
- The yt-dlp reflection adapter depends on the exact resolved 0.18.1 wrapper API and packaged native/QuickJS runtime. It must be exercised on the target device; it reports fallback failure if the runtime/API is incompatible.
- NewPipe/yt-dlp URL viability, paired DASH synchronization, seeking, codec compatibility, subtitle loading, HLS playback and URL expiry/recovery require network/device validation.
- Background playback, notification controls, task removal, PiP, Room migrations and process-death queue restoration require device testing.
- SponsorBlock skip timing and categories, DeArrow/RYD API availability, and related-video extraction depend on upstream services and require testing.

This archive is a consolidated source project, not a signed APK or a build-verified release. Do not mark it production-ready until Android Gradle build, tests, lint and the target-device matrix pass.
