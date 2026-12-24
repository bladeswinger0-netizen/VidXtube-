# Dhwyani — Dual-Experience Product and Architecture Plan

## Product direction

VidxSrot : Peak becomes a dual-experience YouTube entertainment app while preserving its existing video experience.

- **VidxSrot** remains the video-first experience: YouTube discovery, watch pages, recommendations, playlists, subscriptions, queue, PiP and existing playback behaviour.
- **Dhwyani** is a separate audio-first experience entered through a visible transformation control. It has its own navigation, home/discovery surfaces, search, library, playlists, queue, now-playing screen and audio playback controls.
- The transformation control switches presentation and destination context. It must not silently stop, replace, reorder or corrupt the other experience's active queue.
- The two experiences share infrastructure where it is appropriate (YouTube extraction, network transport, Room database, Media3 service, artwork caching) but keep distinct domain models and playback queues.

## Non-negotiable constraints

1. Preserve the existing VidxSrot video experience and its working flows.
2. Preserve application ID `app.vidxtube`, existing app identity and user data.
3. Keep this work isolated on `dhwyani-dual-experience-20261224`; do not alter the existing feature branch or PR #4.
4. Keep the product YouTube-focused. Spotify/YouTube Music-style interaction patterns are design references, not permission to use Spotify APIs, proprietary catalogs, credentials or assets.
5. Dhwyani must play genuine audio resources returned by supported YouTube extraction. Never simulate playback, hide a video surface while still fetching video, or use placeholder catalogue data.
6. Keep one service-owned Media3 player/session. UI surfaces attach through MediaController; do not create competing ExoPlayer instances.
7. Maintain transparent limitations: extraction availability, stream expiry, upstream changes, codecs and device background restrictions must be handled and tested, not promised away.
8. No private signing key is required or requested. Do not merge PRs without explicit approval.

## Current architecture findings

- Single-Activity Compose application; most app navigation and playback orchestration currently lives in `app/src/main/java/app/vidxtube/MainActivity.kt`.
- Existing modules: `:app`, `:core:model`, `:core:network`, `:core:extractor`, `:core:player`, `:core:database`, `:core:community`, `:feature:home`, `:feature:watch`.
- `:core:extractor` uses NewPipeExtractor v0.27.1 and an optional yt-dlp Android fallback.
- `NewPipeProvider` already maps extractor audio streams into `StreamVariant(isAudioOnly = true)`; this is a useful foundation, but not yet a complete audio product.
- `VidXtubePlaybackService` owns the Media3 ExoPlayer and MediaSession. `PlaybackCommands.play` already accepts artist and artwork metadata, so the session can expose music-style metadata without a second player.
- Room v3 currently stores video-oriented subscriptions, feed items, history, playlists, saved videos and a single playback queue. Dhwyani needs explicit audio library/playlist/queue state and safe migrations; it must not overload video records or destructively migrate existing data.
- Current search repository has video, playlist and channel search. A genuine music discovery/search adapter still needs to be implemented and verified against the pinned extractor API.

## Dhwyani functional requirements

### Audio discovery
- Dedicated Dhwyani home with music-first sections and real results only.
- Search for tracks and supported music entities using verified YouTube/YouTube Music extractor capabilities.
- Track, artist/channel and playlist detail surfaces, with graceful empty/error states.
- No fabricated album, artist, duration, popularity or catalogue metadata. Omit unavailable fields.

### Playback
- True audio-only resolution and playback: select an extractor-provided audio resource, request no video rendition, and render a dedicated now-playing UI.
- Background playback through the existing MediaSession service and Android media notification.
- Play/pause, previous/next, seek, repeat, shuffle, playback speed where supported, queue editing and headset/Bluetooth media controls.
- Preserve audio metadata/artwork in MediaSession and notification.
- Recover expired streams by re-resolving the canonical YouTube item while retaining queue identity and playback position where possible.
- Audio queue is separate from the VidxSrot video autoplay list and manual queue.
- Switching modes must not unexpectedly interrupt active playback. Define and test explicit behaviour for video-to-audio and audio-to-video transitions.

### Personal library
- Dedicated audio favourites/saved tracks, audio playlists and play history.
- Persistent ordered audio queue with duplicate policy and safe process-death restoration.
- Room migrations with explicit tests; preserve all existing v1-v3 data.
- Keep user library local by default. Do not introduce raw listening telemetry or inferred mood/profile features.

### Experience and accessibility
- Distinct Dhwyani visual identity within the existing brand family; premium, coherent, responsive Compose UI.
- Transformation control is discoverable, animated tastefully, accessible to TalkBack and respects reduced-motion preferences.
- Dhwyani has its own navigation/back-stack and restores its last destination.
- Proper loading, offline, unavailable, empty, retry and permission states. No demo switches or fake progress.

## Implementation sequence

1. **Architecture foundation:** define experience/mode state, audio domain models, audio repository contract and queue policy. Add unit tests before UI work.
2. **Real discovery:** implement and verify extractor-backed music search/browse, mapping only real metadata. Add paging and failure tests.
3. **Audio persistence:** add Room entities/DAO methods and a versioned non-destructive migration for saved tracks, audio playlists, playlist items, history and queue. Add migration tests.
4. **Playback integration:** add audio-specific resolution and commands using the existing single Media3 service/session. Verify audio-only source construction, metadata, notification, queue transitions, stream refresh and lifecycle restoration.
5. **Dhwyani UI:** build dedicated home, search, library, playlist, queue and now-playing surfaces; add the transformation flow and independent navigation state.
6. **Integration hardening:** regression-test VidxSrot video playback, autoplay, PiP, watch-page restoration, subscriptions and existing database contents. Run unit tests, lint, debug/release APK verification and inspect CI artifacts.
7. **Release readiness:** document real upstream/device limitations and provide a focused physical-device test checklist. No claim of complete production readiness until device tests pass.

## Acceptance criteria

- Existing VidxSrot workflows continue to work without regression.
- Dhwyani search and browse show only actual extractor-backed results.
- Selecting a track resolves and plays an actual audio-only stream with no video request/surface.
- Background audio, notification controls, lock-screen metadata and headset controls work through the same MediaSession.
- Audio queue, library, history and playlists survive process death and app upgrades.
- Transformation between experiences preserves each experience's navigation and queue state.
- Room migrations preserve existing user data.
- Tests cover queue ordering, duplicate handling, mode transitions, resolver failures, stream refresh and migrations.
- CI passes on the new branch. Physical-device playback, notification and lifecycle checks are separately recorded.

## Initial scope boundary

Dhwyani is a YouTube-powered audio experience, not a licensed Spotify clone. It does not promise offline downloads, unrestricted catalogue access, paid-subscription entitlements, proprietary Spotify features or guaranteed playback of every YouTube item. Any later expansion beyond YouTube requires a separate product and legal/technical review.
