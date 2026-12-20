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
