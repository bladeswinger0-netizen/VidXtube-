## Batch 4 — Complete app experience — 2026-12-22

- Search video, playlist and channel result types independently; partial extractor failures are surfaced without hiding successful results.
- Added one-tap subscribe/unsubscribe directly from channel profiles, backed by the existing local Room subscription store and RSS feed.
- Combined channel playlists and videos into one scrollable paged feed so playlist-only and mixed channel tabs remain accessible on smaller screens.
- Preserved existing video/playlist/channel continuation handling, queue order, and playback continuity.

## 1.0.0-peak — VidxSrot : Peak brand and launcher identity — 2026-12-21

- Rebranded the Android launcher as **VidxSrot : Peak**.
- Added an original gold-and-violet V/play/orbit/infinity launcher mark with adaptive-icon support.
- Advanced the app version to `1.0.0-peak` (version code 3) while preserving application ID `app.vidxtube` for update compatibility.
- Updated the media-session fallback title and project documentation to use the new product identity.

## 0.2.0 Power upgrade integration — 2026-12-21
- Fixed SponsorBlock hash-prefix response handling by matching the exact video ID and skip action.
- Added defensive timestamp validation, supported category filtering, DeArrow title marker cleanup and regression tests.
- Preserved the established playback, extraction, persistence and UI architecture instead of overlaying the uncompiled parallel rewrite.

# Changelog

## 0.2.0-dev — consolidated player and watch architecture

- Added DASH video-only/audio pairing to NewPipe stream resolution.
- Added Media3 merged-source playback for paired video/audio resources.
- Added yt-dlp Android fallback invocation and JSON format parsing behind a runtime compatibility boundary.
- Added alternate-extractor eligibility for NewPipe anti-bot/extractor failures while preserving explicit unavailable/private-content failures.
- Added SponsorBlock segment retrieval and service-owned automatic skipping.
- Added DeArrow title and Return YouTube Dislike display integration.
- Added persistent queue storage and Room migration 1 → 2.
- Added periodic watch-progress persistence and resume-position restoration.
- Retained the service-owned player, MediaController watch UI, mini-player, PiP wiring, local library and RSS subscriptions.
- Added stronger source checks and updated build/verification documentation.

## Verification note

No Android Gradle build or device run was possible in the packaging workspace. This changelog records source changes, not claims of runtime success.
