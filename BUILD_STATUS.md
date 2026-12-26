## Current Srot × Infinity 3.0 handoff state — 2026-12-26

- Official app display name: `Srot × Infinity`.
- App version: `3.0` (versionCode 10); application ID and namespace remain `app.vidxtube` for upgrade compatibility.
- Chaquopy dependency-verification fix at `f82153ab5e6faea77e3f909ef33be2adaf723eab` passed both push workflow `51976133740` and PR workflow `51976137387`.
- CI uploaded the unsigned debug APK (`Srot-debug-apk`, 122,641,856 bytes) and source archive (`Srot-source`, 2,484,290 bytes) from the verified pre-rename commit. The rename commit needs its own CI run before its artifacts are considered current.

## Previous Srot handoff state — 2026-12-26

- Product identity: one Srot application with VidxLY (video) and Swarlyx (music); Bhavishya remains deferred.
- Android application ID, namespace, Room identity and legacy preference keys remain unchanged for upgrade/data compatibility.
- CI handoff target: unsigned debug APK plus consolidated source archive only; release APK packaging is intentionally excluded from this workflow.
- Latest recorded CI failure was isolated to missing Gradle dependency-verification trust for the exact Chaquopy 17.2.0 native runtime module. Python tests, Kotlin unit tests, lint and source archive creation passed on that run; the debug APK was not produced.
- Physical-device testing remains the project owner’s final validation step. Do not describe the app as device-verified until that testing is complete.

## Consolidated Swarlyx library experience — 2026-12-26

- Split the music library into Songs, Artists and cached Lyrics views. The saved-song filter/sort controls remain available independently of cached lyric search.
- Added artist group navigation from locally saved artist metadata; album groupings are not claimed because the saved-library schema does not retain album identity.
- Preserved the existing separate queue/history/playlist persistence model and the confirmed clear-library boundary (saved songs only).
- Re-audited service-owned Media3 playback, staged successor transitions, bounded stream recovery and canonical checkpoint persistence. No signed URL/header persistence or true-gapless claim is introduced.
- Re-audited lyrics provider selection, matching, local cache/FTS and romanization; no extra scraper or account credential path was added.
- The exact final commit must pass both push and pull-request workflows. Physical-device validation remains outstanding.

## Player UX refinement — 2026-12-23

- Removed redundant watch-mode app chrome and labels; the video surface keeps its own close control and receives the freed vertical space.
- Kept SponsorBlock, DeArrow and Return YouTube Dislike details out of the default watch-page content. Quality, speed, captions and SponsorBlock controls are grouped behind the player settings entry.
- Rebuilt player settings as a compact three-area control centre (Playback, Captions, Enhance) with horizontal quality/speed selectors, subtitle appearance controls and expandable SponsorBlock categories.
- English subtitles are selected by default when an English track is available; an explicit saved language or captions-off choice takes precedence.
- The same MainActivity and service-owned MediaController now enter native Android PiP directly; the duplicate second PiP Activity was removed so one PlayerView remains attached to one playback session. This is a source-level lifecycle correction, not proof of device-level PiP rendering.
- Replaced the tall multi-row playback dock with a compact timeline/transport strip; chapter, caption and advanced options remain in the settings sheet.
- The floating mini-player can be dragged throughout the app's usable content area and stays within screen bounds; it no longer snaps back to two corners.
- The watch-page creator row is no longer wrapped in a redundant elevated card, and subscribe actions use a compact 36dp treatment.
- The manual queue is collapsed by default so its restore errors, reorder controls and full list do not displace the video and real related-video recommendations; viewers can expand it on demand.
- Video quality choices are now full-width rendition rows with a prominent resolution and a separate compact line for frame rate, delivery, audio merge and codec details; clipped two-column chips are removed.
- Fullscreen uses a compact icon affordance, and chapter navigation is retained inside Playback settings rather than consuming video overlay space.
- Search query/open state is persisted, and missing result lists are re-fetched when the activity is recreated. Returning from PiP restores the search underneath the floating mini-player when the viewer launched playback from search. Search sections are ordered Videos, Playlists, then Channels.
- Target-device verification is still required for PiP video rendering, free-drag feel and real stream behavior.

# Srot — consolidated build status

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
- Watch curtain/mini-player, mini-player live MediaController video surface, compact play/pause/close controls, drag-to-collapse and left/right bottom-corner snapping; the main and floating Media3 surfaces use SurfaceView, while native PiP now reuses the main Activity's existing video surface (device confirmation still required).
- Immersive player supports landscape fullscreen, double-tap ±10-second seeking, playback speed, hold-to-2×, captions, chapters, scrub previews and controls that auto-hide after 4.5 seconds of active playback and reappear on player tap or pause.
- Player UI refresh adds a compact violet-accented transport dock, animated chrome, a scrollable playback-settings sheet for speed and caption language/appearance, and a two-row layout tuned for narrow screens.
- The focused watch page hides redundant app chrome and community labels; video quality and SponsorBlock controls live in the player settings sheet, with SponsorBlock categories collapsed by default.
- Up Next now seeds from the distinct real related-video rail returned for the current video; the first visible recommendation is next, followed by the remaining recommendations in displayed order. Each new video refreshes that recommendation sequence when available.
- When that recommendation rail is exhausted or empty, autoplay no longer silently resumes the original search/playlist results; it moves to the user's manually queued item if one exists, otherwise playback ends.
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

- Commit `c39f4c7d53544f81d2f3f0e5d71a54cd30e1a26c` passed both GitHub Actions workflows on 2026-12-23: push run `51243963233` and pull-request run `51243972214`.
- Those runs verified the thumbnail-led Home feed and cancellation-safe image loading at that commit. A later Home feed refinement adds publication dates and indexed video lookup; its CI is pending and is not yet covered by this baseline.
- The workflows include source-integrity checks, unit tests, Android lint, debug APK assembly, unsigned release APK assembly, dependency-graph capture and artifact uploads.
- The release artifact is unsigned. CI success does not establish device playback or production readiness.
## Release APK structural inventory

- Added `scripts/apk_inventory.py` and a CI step that inspects the actual unsigned release APK after assembly.
- The report verifies ZIP CRC integrity, rejects duplicate archive paths, checks the package ID with the Android `aapt` tool, records APK SHA-256 and size, and lists packaged native libraries by ABI with per-library sizes and hashes.
- Notice-like archive paths are reported only as candidates. This is not a license determination, a complete SBOM, a native-code audit or proof of GPL compliance.
- The inventory artifact is generated by CI as `VidxSrot-Peak-apk-inventory`; the commit introducing this check must pass both push and pull-request workflows before it is treated as verified.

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
- App version: `1.0.2-peak` (version code 5).
- Application ID intentionally remains `app.vidxtube` to preserve in-place update compatibility.
- Custom adaptive launcher icon uses the original V/play/orbit/infinity visual identity.
