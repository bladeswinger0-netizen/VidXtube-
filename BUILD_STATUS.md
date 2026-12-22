# VidxSrot : Peak consolidated source build status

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

## Latest verified CI baseline

- Commit `7367b102a3aa540f4a7fc35a4078524bc8e5b9fd` passed both GitHub Actions workflows on 2026-12-23: push run `51142973584` and pull-request run `51142986204`.
- The workflows completed successfully for this exact commit, including source-integrity checks, unit tests, Android lint, debug APK assembly, unsigned release APK assembly, dependency-graph capture and artifact uploads.
- The release artifact is unsigned. CI success does not establish device playback or production readiness.

## Remaining verification

- The yt-dlp reflection adapter depends on the exact resolved 0.18.1 wrapper API and packaged native/QuickJS runtime. It must be exercised on the target device; it reports fallback failure if the runtime/API is incompatible.
- NewPipe/yt-dlp URL viability, paired DASH synchronization, seeking, codec compatibility, subtitle loading, HLS playback and URL expiry/recovery require network/device validation.
- Background playback, notification controls, task removal, PiP, Room migrations and process-death queue restoration require device testing.
- SponsorBlock skip timing and categories, DeArrow/RYD API availability, and related-video extraction depend on upstream services and require testing.
- Gradle dependency metadata verification is enabled in `gradle/verification-metadata.xml`; SHA-256 checksums are recorded for resolved artifacts. Signature verification remains disabled, and two narrowly scoped trusted-artifact exceptions (Media3 DASH 1.11.1 and the pinned AAPT2 binary) remain documented for artifacts without committed checksums.

This archive is a consolidated source project, not a signed APK or a device-verified release. Do not mark it production-ready until the target-device matrix and release security gates pass.


## 0.2.0 Power upgrade integration (2026-12-21)

- Compared the supplied 0.2.0-dev tree against this working base. The supplied tree is a parallel rewrite and was not overlaid because it removes existing service-owned playback, stream metadata, yt-dlp fallback, Room migrations, queue/history/playlist behavior and established UI flows.
- Ported the highest-impact isolated correctness fix: SponsorBlock hash-prefix responses are now filtered by the exact requested video ID and skip action before timestamps reach playback.
- Added category validation, video-ID validation, finite/range validation, stable sorting, and DeArrow title marker cleanup.
- Added focused SponsorBlock response parser regression tests.
- Preserved the current Media3 service/player, NewPipe + yt-dlp extraction architecture, database schema/migrations, app UI and existing Termux build fixes.
- The 0.2.0-dev proxy, downloads, subscription import/export, replacement UI and replacement playback service were not merged: they require additional product wiring, API compatibility work or would duplicate/replace stronger existing implementations.
- This integration package has source/static checks only in this environment. Re-run Gradle tests, lint and APK assembly in Termux before installing. Device/network playback behavior remains unverified.


## Batches 1–5 — automated status

- Batch 1 playback/session stability and Batch 2 extraction/streaming reliability were completed with passing push and pull-request workflows on their respective exact branch heads.
- Batch 3 SponsorBlock/DeArrow/Return YouTube Dislike hardening completed with passing push and pull-request workflows.
- Batch 4 search resilience and channel-profile browsing/subscription updates passed both workflows on commit `0308ade3852b76282fd0214319cb8df192599397` (push run `51134651915`, pull-request run `51134660099`).
- Batch 5 final hardening completed on 2026-12-23. Both push and pull-request workflows passed on exact branch head `7367b102a3aa540f4a7fc35a4078524bc8e5b9fd` (push run `51142973584`, pull-request run `51142986204`). This is automated CI evidence, not a release approval.

## Batch 5 — Final hardening and release preparation

- Added source structure/security checks to CI and extended the source audit to cover the isolated SABR framing module and bounded parser regression tests. This is protocol groundwork, not SABR playback support.
- Corrected Termux Android SDK instructions to Platform 37.1 and Build Tools 37.0.0 while retaining targetSdk 36.
- Added a retained release runtime dependency graph artifact; it is not a complete SBOM.
- Kept Gradle dependency checksum verification enabled and documented two trusted-artifact exceptions; signature verification remains disabled.
- Both push and pull-request workflows passed on exact commit `7367b102a3aa540f4a7fc35a4078524bc8e5b9fd`.

## Batch 4 — Complete app experience

- Added profile-level subscription controls and made channel tab content use a single scrollable feed for mixed playlist/video content.
- Search now loads video, playlist and channel results independently and reports partial failures without suppressing successful result types.
- Push and pull-request workflows passed on the exact Batch 4 branch head; physical-device and live YouTube extraction validation remain separate release gates.

## 1.0.0-peak brand update

- Launcher label: `VidxSrot : Peak`.
- App version: `1.0.0-peak` (version code 3).
- Application ID intentionally remains `app.vidxtube` to preserve in-place update compatibility.
- Custom adaptive launcher icon uses the original V/play/orbit/infinity visual identity.
