# Srot × Infinity 3.0 — VidXtube consolidated Android source project

**Application ID:** `app.vidxtube`
**Version:** `3.0.0-infinity-dev` (versionCode 10)
**Minimum Android:** 8.0 (API 26)
**Target SDK:** 36
**Language/UI:** Kotlin, Jetpack Compose, Media3

Srot × Infinity 3.0 is the consolidated Android experience built around the VidXtube application identity, with VidxLY video and Swarlyx music surfaces sharing one playback service. The application ID remains `app.vidxtube` so this branded upgrade can update existing installations without changing package identity. Morphe is used as a behavioral and UX research reference only. This project does not copy Morphe's proprietary source, modify or redistribute Google's YouTube APK, spoof Google identity, bypass signatures, or promise access to restricted content.

## Included systems

- Multi-module Android project with Compose Material 3 app shell.
- Shared Horizon Capsule mini-player for VidxLY and Swarlyx, with MediaController-backed transport, bounded horizontal seek gestures, upward expansion and organ morph entry.
- Cross-organ VidxLY ⇄ Swarlyx handoff through the existing service-owned Media3 session, with a 350 ms Quantum Morph transition, Android 13+ AGSL refraction render effect, older-device Canvas fallback and haptic detent.
- Optional persisted Auto PiP on Morph preference for an actively playing video when entering Swarlyx; audio-only playback is not sent to PiP.
- Media3 PCM pass-through spectrum tap (PCM 16-bit and float), publishing 48 logarithmic display bands and bass RMS without microphone access or audio recording.
- Swarlyx Chrono-Disc with rotation-vector tilt, 360-degree position-linked waveform scrub ring, bounded inertial seek and a bass-reactive AGSL Fluid Nebula with a lightweight fallback.
- NewPipe search and extraction adapter.
- Progressive stream selection plus paired NewPipe DASH video-only/audio resources, merged in Media3; HLS fallback when no direct rendition is returned; audio-only renditions are selectable from the quality menu.
- NewPipe VTT/SRT/TTML caption tracks are attached to Media3; persistent caption language, text-size and high-contrast controls are available, and supported tracks can be exported as plain-text transcripts to the clipboard.
- Optional yt-dlp Android fallback adapter using the bundled `youtubedl-android` runtime. It requests public format metadata and does not add cookies or attempt access-control circumvention.
- Service-owned Media3 ExoPlayer and MediaSession, MediaController UI attachment, background playback and native single-Activity PiP using the same video surface.
- Watch page, swipe-down mini-player, queue controls, persisted queue restoration and queue-item play/removal.
- Live creator subscription state with subscribe/unsubscribe actions from watch and channel-profile surfaces, plus isolated per-channel feed refresh failures.
- Playback-error retry surface and playback-position preservation when switching quality.
- Room-backed subscriptions, public RSS feed cache, history/resume position, playlists and saved videos.
- Paged YouTube video, playlist and channel search with independent failure handling so one unavailable result type does not hide successful results; channel profile pages with extractor-provided Videos, Shorts, Live, Playlists, About and Community tabs, profile-level subscribe/unsubscribe, and RSS fallback.
- SponsorBlock segment retrieval with exact-video filtering, validated skip ranges, persistent enable/disable and per-category preferences, and service-side automatic skipping.
- DeArrow community title and timestamp-selected thumbnail support; Return YouTube Dislike likes, dislikes and like-ratio display.
- Bounded thumbnail memory cache, bounded network timeouts and graceful optional-service failures.
- Unit-test sources (including SponsorBlock response regression coverage), static source checks, Termux verification script, build notes and dependency/license inventory.

## Playback architecture

`NewPipeProvider` exposes progressive combined renditions, paired DASH video/audio renditions, and HLS when no direct rendition is available. For a paired DASH rendition, the resolver returns both URLs and the playback service constructs a Media3 `MergingMediaSource`. The watch UI does not own ExoPlayer; it attaches a `MediaController` to `VidxlyPlaybackService`.

VidxLY and Swarlyx use separate Media3 services and sessions: `VidxlyPlaybackService` (`vidxly_session`, notification `1001`) owns video playback, while `SwarlyxPlaybackService` (`swarlyx_session`, notification `1002`) owns audio playback. `PlaybackFocusManager` pauses the other organ when playback starts. Swarlyx song search, audio extraction, radio and lyrics are owned by `SwarlyxViewModel`; VidxLY selection and adaptive renditions are owned by `VidxlyViewModel`.

`VideoExtractionRepository` calls the primary provider first and invokes yt-dlp only for failures classified as eligible for an alternate extractor. Explicitly unavailable, private, removed, age-restricted and members-only errors are not blindly retried. The yt-dlp adapter is isolated with reflection to tolerate wrapper API variations; its actual runtime API, QuickJS/native ABI availability and output format must be verified on device. It is not an anti-bot or access-control bypass.

## Build verification and remaining limitations

The GitHub Actions workflow runs Android unit tests, lint, debug APK assembly and unsigned release APK assembly, and uploads those APKs plus a consolidated source archive. It also produces a structural inventory of the actual release APK: ZIP integrity, package identity, APK hash/size and packaged native libraries grouped by ABI with per-library hashes. Notice-like paths are only candidates, not proof of license compliance. A green CI run confirms those automated checks for the exact commit; it also retains the resolved release runtime dependency graph for compliance review. Neither the inventory nor dependency graph is a complete SBOM, native-license audit or confirmation of physical-device playback, YouTube stream availability or production readiness.

Physical-device validation is still required for NewPipe/yt-dlp extraction, DASH synchronization and seeking, HLS, codec compatibility, stream expiry recovery, background playback, notification controls, PiP, subtitles and Room migration/process-death behavior.

YouTube extraction is subject to upstream changes, network/IP restrictions, consent/age/private-content rules and expiring stream URLs. No app can honestly guarantee every video or every resolution. DASH pairing is implemented for the extractor's returned direct resources; adaptive manifest behavior and codec/device compatibility still require real-device testing.

The current watch page offers same-channel RSS uploads as recommendations. It does not claim to reproduce YouTube's private personalized recommendation ranking. Captions and track selection rely on Media3's available tracks and require validation against actual extractor results. Community integrations are read-only except SponsorBlock automatic skipping and category preferences; SponsorBlock segment voting/submission and DeArrow/RYD voting are not implemented. In-app downloads, subscription import/export, a user-configurable proxy, bilingual simultaneous captions and casting are not implemented.

## Build

Use a JDK and Gradle/Android Gradle Plugin combination compatible with the versions pinned in the project. Install Android SDK platform 37.1 and Build Tools 37.0.0 (the app targets Android 36 at runtime), then run:

```bash
bash scripts/check_source_only.sh
gradle test :app:assembleDebug :app:lintDebug --no-daemon --console=plain
```

For Termux, follow `scripts/termux-setup-notes.md`, then run:

```bash
bash scripts/verify_termux.sh
```

The script checks the generated `app/build/outputs/apk/debug/app-debug.apk` and prints its SHA-256. This archive intentionally does not ship a fabricated or unverified APK.

## Modules

| Module | Responsibility |
|---|---|
| `:app` | Compose application, search/watch UI, controller attachment and navigation |
| `:core:model` | Video and stream domain models |
| `:core:network` | Shared OkHttp transport and public YouTube RSS |
| `:core:extractor` | NewPipe primary and yt-dlp fallback adapters |
| `:core:player` | Media3 service, MediaSession, DASH source merge and SponsorBlock skipping |
| `:core:database` | Room persistence, queue and schema migration |
| `:core:community` | SponsorBlock, DeArrow and Return YouTube Dislike APIs |
| `:core:sabr` | Isolated, bounded UMP envelope framing foundation; not yet a SABR playback implementation |
| `:feature:home` | Home, Explore, Subscriptions and Library surfaces |
| `:feature:watch` | Watch screen components |

## Privacy

- No account sign-in, OAuth or analytics SDK is included.
- Watch history, queue, subscriptions, saved items and playlists are stored locally.
- Public RSS and community enhancement lookups send the relevant channel/video identifiers to their respective public services. Transcript export fetches only the selected public caption track when the user taps Copy transcript.
- No raw listening history is uploaded by this application code.

## Licensing

Review `LICENSES/DEPENDENCIES.md` before distribution. Gradle now verifies dependency metadata checksums against the committed verification metadata; artifact signature verification remains disabled where upstream signatures are unavailable. NewPipeExtractor and yt-dlp Android components carry GPL-3.0 obligations; verify all transitive/native licenses, notices and corresponding-source requirements for the exact shipped build. The dependency inventory is not yet a complete generated SBOM.
