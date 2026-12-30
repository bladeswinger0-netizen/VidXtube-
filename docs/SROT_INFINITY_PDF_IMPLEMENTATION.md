# Srot × Infinity master PDF — implementation ledger

**Controlling specification:** `SrotInfinity_Master_Swarlyx_VidxLY_Spec.pdf`
**Source branch:** `srot-infinity-3.0-engineering-20261229`
**Application version:** `3.0.0-infinity-dev`

## Architecture mapping

| PDF requirement | Source implementation |
|---|---|
| Independent VidxLY Media3 service | `core/player/.../VidxlyPlaybackService.kt` |
| VidxLY session and notification | `vidxly_session`, notification `1001` |
| Independent Swarlyx Media3 service | `app/.../swarlyx/service/SwarlyxPlaybackService.kt` |
| Swarlyx session and notification | `swarlyx_session`, notification `1002` |
| Mutual pause between organs | `core/player/.../organ/PlaybackFocusManager.kt` |
| VidxLY state owner | `app/.../vidxly/VidxlyViewModel.kt` |
| Swarlyx state owner | `app/.../swarlyx/SwarlyxViewModel.kt` |
| NewPipe audio-only extraction | `app/.../swarlyx/extraction/SwarlyxAudioExtractor.kt` using the shared `NewPipeRuntime` |
| InnerTube song search | `app/.../swarlyx/search/YtMusicInnerTubeClients.kt`, WEB_REMIX song filter |
| InnerTube radio | `YtMusicRadioQueueClient`, RDAMVM seed playlist |
| LRCLIB primary lyrics | `app/.../swarlyx/lyrics/SwarlyxLyricsClients.kt` |
| InnerTube lyrics fallback | `YtMusicInnerTubeLyricsClient` |
| Independent service registrations | `app/src/main/AndroidManifest.xml` |
| NewPipe version / desugaring | `gradle/libs.versions.toml`, `app/build.gradle.kts` |

## Behavioural boundaries

- VidxLY retains video extraction, adaptive renditions, captions, SABR/DASH/HLS and video watch history.
- Swarlyx resolves a fresh audio-only URL for each selected track and never persists that expiring URL.
- A single-track selection replaces the Swarlyx queue and starts immediately; a multi-track selection persists the selected queue and starts the selected index.
- Next/Previous use the Swarlyx ViewModel and its queue policy. RDAMVM recommendations append to the persisted Swarlyx queue and do not replace VidxLY's video Up Next list.
- The two service controllers are registered with `PlaybackFocusManager`; starting playback in either organ pauses the other organ.
- Swarlyx EQ/preset/preamp commands target `SwarlyxPlaybackService`, not `VidxlyPlaybackService`.
- Swarlyx lyrics use LRCLIB first and the YouTube Music InnerTube fallback when LRCLIB has no synced result. Existing lyrics UI/cache remains available.

## Verification checklist

- [x] Both service classes exist and are registered.
- [x] Service IDs and notification IDs match the PDF.
- [x] SwarlyxScreen connects to SwarlyxPlaybackService.
- [x] VidxLY and Swarlyx ViewModel source owners are present and integrated.
- [x] VidxLY service no longer contains `audioOnlyActive` or `EXTRA_AUDIO_ONLY` service state.
- [x] Swarlyx extraction/search/radio/lyrics source paths are present.
- [x] Source-only architecture assertions pass for the new dual-service wiring.
- [ ] Android Gradle compile and Kotlin compiler diagnostics with the complete Android classpath.
- [ ] Unit tests and lint.
- [ ] GitHub Actions workflow green.
- [ ] Debug APK generated and inspected.
- [ ] Physical-device verification: both notifications, service separation, mutual pause, song tap, Next/Previous, queue persistence, radio append, lyrics sync, app background/foreground and no crashes.

**Status:** source implementation written; build and runtime verification pending. No push or release is represented by this document.

### Manifest ownership correction — 2026-12-30
- Removed the duplicate VidxLY service declaration from the app manifest. The `core:player` library manifest is the single owner of `VidxlyPlaybackService`; the app manifest owns `SwarlyxPlaybackService`. The merged manifest therefore receives one declaration per independent Media3 service.
- Added a source assertion to prevent reintroducing the duplicate.
- Android manifest-merger execution remains pending because Gradle is unavailable in this environment.
