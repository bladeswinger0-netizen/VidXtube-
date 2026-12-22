# Changelog

## 1.0.0-peak — "VidxSrot : Peak" (2026-12-21)
- Renamed app to **VidxSrot : Peak** (`@string/app_name`, top bar, notification fallback title).
- New original adaptive launcher icon "Singularity Orbit" (background, foreground, monochrome/themed layer) + round variant; source SVG in docs/brand.
- Player screen: removed the "Minimise | Now playing | Close" top bar; video is flush to the top with overlay chevron (minimise) and close buttons.
- Action row is now a single-line horizontally scrolling row (no more "Playli-st" / "Subsc-ribe" wrapping).
- Codec/bitrate telemetry moved out of the Quality button into a toggleable "Stats for nerds" panel; Quality button shows a short label (e.g. 1080p60).
- Playback service: 1s start buffer / 90s max buffer load control and WAKE_MODE_NETWORK for background playback (WAKE_LOCK permission added).
- Home tab is now a live feed: Continue watching (Room history with progress bar) and Latest from subscriptions (cached RSS feed), plus topic chips; the static landing card is gone.
- Player: double-tap left/right half to seek -10s/+10s; vertical drag on the left third changes brightness, on the right third changes volume.
- Home cards show thumbnails (shared loader), placeholder text now reads VIDXSROT.
- On-screen indicator for seek, brightness and volume; controls auto-hide after 3s.
- Automatic stream recovery: on HTTP-status / network playback errors (e.g. expired 403/410 URLs) the app re-extracts fresh stream URLs and resumes from the saved position, up to 3 times per video, then shows a retry message.
- versionName 1.0.0-peak, versionCode 3.
- NOT build-verified (no Gradle/Android SDK in the authoring workspace).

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
