# Reference Repository Research — VidxSrot : Peak ⇄ Swarlyx of Dhwyani

Research snapshot: 2026-12-25. This is a source-level architecture review, not a claim that third-party code has been copied or integrated. Repository default branches were inspected alongside the specific implementation files listed below. Re-check upstream before any future adoption because these projects evolve quickly.

## Product boundary

The target remains one Android application with two complete UI personalities:
- **VidxSrot : Peak** — video-first YouTube experience.
- **Swarlyx of Dhwyani** — music-first YouTube Music experience.
- One long-lived playback service/session and one canonical playback state; changing personality changes presentation and track policy, not the media identity, queue, or playhead.

This repo already has a multi-module Kotlin/Compose/Media3 foundation, a service-owned ExoPlayer + MediaSession, NewPipe-based progressive/DASH extraction, paired video/audio renditions, an audio-only flag, and a shared playback command surface. The current shell still has a Dhwyani navigation destination rather than a fully independent Swarlyx shell. The next architectural task is therefore to introduce an explicit experience state and shell boundary without replacing the existing player.

## Repository-by-repository findings

### 1. Flow — https://github.com/Flow-Tube/Flow
- Inspected: repository tree, architecture wiki, `VideoPlayerService.kt`, `YouTubeMusicService.kt`, README and license.
- Strong ideas: Hilt entry-point service wiring; service-owned MediaSession; diagnostics around actual player state; distinct service/UI responsibilities; dedicated YouTube Music catalog access via InnerTube; SponsorBlock segment policy separated into resolver/handler/action-policy pieces.
- Apply: use a distinct music catalog/search adapter and keep service diagnostics / error recovery first-class. Keep SponsorBlock resolution and skip policy separate from the service's rendering code.
- Do not transplant: FlowNeuro or service implementation wholesale. Its README states GPL-3.0 and expressly requires derivative projects to remain GPL-3.0.

### 2. Metrolist — https://github.com/MetrolistGroup/Metrolist
- Inspected: repository tree, README, `AndroidPlaybackController.kt`, `AndroidQueueCoordinator.kt`, playback package.
- Strong ideas: explicit playback controller interface; immutable UI-state projection combining current item, play state, position, duration, queue, current index, sleep timer and video-mode status; explicit queue coordinator and generation-aware commands; video-mode controller as a playback concern, not a screen-local side effect.
- Apply: make a small app-owned `PlaybackController`/state contract for both shells, expose current position and playback generation, and keep queue mutations behind one coordinator. This directly addresses mode-switch continuity and stale command races.
- Caution: GPL-3.0. The organization also maintains InnerTubeX and QuackJS as separate components; review each license independently before any reuse.

### 3. SimpMusic — https://github.com/maxrave-dev/SimpMusic
- Inspected: repository tree, current README and license terms.
- Strong ideas: multi-platform UI separation, multiple player presentations, audio FX architecture, playback UI abstraction and comprehensive lyrics provider coverage.
- Apply: use its feature taxonomy as a checklist for player styles, audio effects, lyrics-source priority and diagnostics; implement independently against this app's existing Media3 service.
- Important restriction: current README says GPL-3.0 with additional Section 7 conditions, including source disclosure/attribution/name and icon requirements, and says AI-driven unattended contributions are not accepted. Do not copy source or present it as a code donor. Treat it as a research reference only unless the project owner explicitly approves the license/attribution obligations and all contribution rules can be met.

### 4. InterTune / OuterTune — https://github.com/ItzSkyeYT/InterTune and https://github.com/OuterTune/OuterTune
- Inspected: InterTune README/tree, `LyricsClock.kt`, `LyricsHelper.kt`; OuterTune README.
- Strong ideas: lyrics clock isolated from provider lookup; multiple lyrics sources with explicit ordering; persisted lyrics; transliteration/romanization helpers; robust fallback handling for stream failures; combined local + YouTube Music queue; clear playback troubleshooting docs.
- Apply: separate lyrics retrieval/matching from the playback-clock synchronizer; keep lyric line timing tied to the canonical player position; use provider adapters and explicit confidence/match rules. Treat InterTune's documented 403 recovery strategies as operational failure handling, not a guarantee streams never fail.
- Status/license: InterTune is GPL-3.0-only and is the actively maintained successor/fork recommended by OuterTune's own README. OuterTune states it is no longer actively developed. Do not base new work on stale OuterTune code when InterTune has evolved it.

### 5. Sonique — https://github.com/07-Ansh/Sonique
- Inspected: repository tree, README, architecture and feature descriptions.
- Strong ideas: Clean Architecture modules; KMP/Compose shared UI with platform-specific playback; Media3 playback; NewPipe/YouTube Music service integration; crossfade adapter; SponsorBlock and multiple lyrics providers.
- Apply: study the module boundary between shared UI/domain and Android media service; borrow no code until its actual source module/license and transitive dependency notices are reviewed. Its public repository includes a MediaServiceCore submodule, so inspect that dependency separately before considering any implementation reuse.
- License: GPL-3.0.

### 6. SMusic — https://github.com/devxrohan/SMusic
- Inspected: repository tree, README, lyrics subsystem file inventory and declared architecture.
- Strong ideas: provider-based lyrics architecture with source ordering; separate audio-effects/DSP controls; persisted player-style preferences; low-data behavior; explicit distinction between guest and account-scoped state.
- Apply: define lyrics provider interface and deterministic fallback order; keep DSP settings separate from playback UI; keep all recommendations/history local and transparent if ever added.
- Caution: GPL-3.0. Its README describes a broad feature set; treat feature claims as leads for code inspection, not proof of correctness.

### 7. Prism — https://github.com/Yigder/Prism
- Inspected: repository tree, README, `PlaybackService.kt`, Android test inventory and license.
- Strong ideas: playback service implementation with broad regression test coverage; test cases for playback recovery, queue selection, playback modes, player controls and UI behavior; lyric source diversity, karaoke and local mixes.
- Apply: most useful as a test-design reference. Add deterministic tests for mode morph at non-zero playhead, paused vs playing state, queue identity/order, audio/video track policy, service reattachment and failed stream recovery.
- License: GPL-3.0-or-later. Review exact file notices and dependencies before any code reuse.

### 8. NewPipeExtractor — https://github.com/TeamNewPipe/NewPipeExtractor
- Inspected: repository tree, public extractor API and YouTube service source inventory.
- Strong ideas: provider/service abstraction; distinct extractors for search, playlists, channels, comments and streams; normalized stream/metadata models; continuation paging.
- Apply: retain NewPipe behind our own `ExtractionProvider` interface. Keep extraction and stream selection out of Compose; normalize headers, expiry, MIME type, audio/video pairing, captions and chapters before handing a resolved item to the player.
- License: GPL-3.0. Check the exact artifact/version and notices; this project already depends on NewPipe, so preserve and verify its compliance rather than copying upstream implementation files.

### 9. ytmusicapi — https://github.com/sigma67/ytmusicapi
- Inspected: repository tree, README and search/auth mixin inventory.
- Strong ideas: InnerTube request/response mapping for search, browse, albums, playlists, artists and library operations; explicit authentication helper modules; locale and continuation handling.
- Apply: use as a protocol/reference specification for catalog behavior and test fixtures. It is Python, not an Android library; do not add a Python runtime or server merely to use it. Implement required Android calls in a dedicated Kotlin InnerTube client or use a compatible Kotlin implementation after independent review.
- License: MIT. It is unofficial and may require request-shape maintenance as YouTube Music changes.

## Cross-repository architecture recommendation

1. **Experience layer:** introduce `ExperienceMode.VIDEO | MUSIC` and two top-level shells with independent navigation/back-stack and presentation state. The transform control changes only this mode.
2. **Canonical playback state:** independent organ state contracts: VidxLY owns video identity, rendition, position and captions; Swarlyx owns audio identity, queue, lyrics, repeat/shuffle and playback generation. `PlaybackFocusManager` coordinates mutual pause without merging those states.
3. **Track policy:** in Music mode, prefer a true audio-only rendition where available; if continuing an existing paired DASH session, disable/remove the video track only through a tested Media3 track-selection path. Do not restart from a newly resolved URI just to change shell.
4. **Queue coordinator:** all play/next/add/remove/reorder/autoplay operations pass through one coordinator with generation tokens; video and music screens observe the same queue state but may present different metadata/actions.
5. **Catalog vs resolver separation:** YouTube Music InnerTube catalog search/browse is not the same operation as resolving a playable media stream. Keep catalog results, normalized song metadata, and stream resolution separate.
6. **Lyrics subsystem:** provider adapters -> matching/scoring -> persisted result -> clock synchronizer reading the service playhead. UI only renders state and seeks through the controller.
7. **Resilience:** classify retryable/expired/region/consent/unsupported failures; refresh stream metadata only when required; never silently replace a current track or reset its playhead.
8. **Privacy:** no inferred mood, hidden listening telemetry or remote taste profile. Any future recommendations should be local, explainable and opt-in.

## Prioritized implementation decisions

**Adopt now (independent implementation):**
- Experience mode + separate shell roots.
- Playback controller/state-flow boundary and queue coordinator.
- Explicit video/audio track policy with no new playback session on transform.
- Lyrics provider interface and clock based on live MediaController position.
- Stream-resolution diagnostics and playback-recovery tests.

**Research further before implementation:**
- Crossfade (must verify Media3 player/session architecture and gapless behavior).
- Advanced DSP (avoid stacking AudioEffects instances or losing audio session IDs on player rebuild).
- Android Auto, casting and listen-together (not required for first dual-shell milestone).
- Pocket sensor auto-transform, Drop-Sync and Studio/Live matching (later opt-in features; avoid surprise mode switches).

**Do not copy directly:**
- GPL-3.0 code from Flow, Metrolist, InterTune, Sonique, SMusic, NewPipeExtractor without honoring GPL and file-level notices.
- SimpMusic code without meeting its additional Section 7 terms and contribution policy.
- Any third-party binaries/submodules before dependency/license audit.

## Current project gap

The current app has `VidxlyPlaybackService`, `PlaybackCommands`, a NewPipe-backed `VideoExtractionRepository`, and an audio-only playback flag. It does not yet have the complete two-shell architecture described above. The most urgent implementation is not a visual redesign: it is a canonical playback controller and an explicit experience-mode shell boundary, with tests proving that transform does not replace the active MediaItem or reset the playhead.

## Validation gates

- Unit tests: experience-mode reducer, queue coordinator, playback-generation/stale-command protection, stream variant selection, lyrics matching and clock.
- Instrumented/device tests: transform while playing and paused; video -> music -> video at non-zero position; mini-player collapse/expand; background/lockscreen continuity; quality changes; queue next/autoplay; audio-only data path.
- CI success is necessary but not sufficient. Physical-device playback, network/stream expiry and gesture behavior must be tested before calling the product complete.

## Source links

- Flow architecture: https://github.com/Flow-Tube/Flow/wiki/Architecture-%26-Development
- Flow service: https://github.com/Flow-Tube/Flow/blob/main/app/src/main/java/io/github/aedev/flow/service/VideoPlayerService.kt
- Metrolist playback controller: https://github.com/MetrolistGroup/Metrolist/blob/main/androidApp/src/main/kotlin/com/metrolist/android/playback/AndroidPlaybackController.kt
- Metrolist queue coordinator: https://github.com/MetrolistGroup/Metrolist/blob/main/androidApp/src/main/kotlin/com/metrolist/android/playback/AndroidQueueCoordinator.kt
- InterTune lyrics clock: https://github.com/ItzSkyeYT/InterTune/blob/visionos-fix/app/src/main/java/com/dd3boh/outertune/lyrics/LyricsClock.kt
- Prism playback service: https://github.com/Yigder/Prism/blob/main/app/src/main/java/com/prism/music/playback/PlaybackService.kt
- NewPipeExtractor: https://github.com/TeamNewPipe/NewPipeExtractor
- ytmusicapi: https://github.com/sigma67/ytmusicapi
