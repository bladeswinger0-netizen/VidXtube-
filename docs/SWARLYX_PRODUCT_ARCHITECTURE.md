# Swarlyx — Dual-Experience Product and Architecture

**Swarlyx tagline:** “Your Sound. Your World. Unbound.”

## Product direction

VidxSrot : Peak is becoming a dual-experience YouTube entertainment app:

- **VidxSrot** remains the video-first YouTube experience and retains its own video autoplay, manual queue, watch flow, recommendations, subscriptions and PiP.
- **Swarlyx** is the audio-first experience, entered through the transformation control. It has independent discovery, artist and collection browsing, saved library, local playlists, listening history, audio queue and now-playing controls.
- Both modes use the same service-owned Media3 player and MediaSession. The transformation changes the stream mode while preserving the current item and playback position where possible.
- Audio queue state is distinct from the VidxSrot video autoplay list. Audio repeat/shuffle must never consume or reorder the video queue.

## Non-negotiable constraints

1. Preserve existing VidxSrot behaviour and user data.
2. Keep this work isolated on the current dual-experience PR branch; do not alter PR #4.
3. Keep the product YouTube-focused. Spotify/YouTube Music interaction patterns are references, not permission to use Spotify APIs, proprietary catalogs or assets.
4. Use genuine NewPipeExtractor results and actual audio-only streams. Never simulate playback or invent metadata.
5. Keep one service-owned Media3 player/session; UI attaches through MediaController.
6. Persist canonical YouTube IDs/URLs, never expiring stream URLs.
7. Do not introduce raw listening telemetry, inferred mood profiles or background tracking.
8. No private signing key is required or requested. Do not merge PR #5 without explicit approval.

## Current architecture and honest implementation status

- Single-Activity Compose application; navigation and playback orchestration still live primarily in `app/src/main/java/app/vidxtube/MainActivity.kt`.
- Swarlyx now renders inside a dedicated Compose `Scaffold` with its own branded top bar and persistent transformation control; the VidxSrot app bar and bottom navigation are hidden while that shell is active. The two shell roots now use an explicit persisted `ExperienceMode` independent of VidxSrot's video `Destination`. Swarlyx UI state is wrapped in a dedicated saveable-state namespace, while the VidxSrot destination and watch-page state remain intact when transforming between shells.
- The shared Media3 handoff no longer replaces the current stream when entering Swarlyx. The music controller reports its live playhead and `playWhenReady` state to the app coordinator. Returning from a true audio-only track resolves a video rendition at that captured position and restores the prior play/pause intent. Audio-only playback now has a dedicated resolver path: it accepts the primary provider only when it returns a genuine audio-only rendition, otherwise it invokes the configured yt-dlp fallback even if the primary provider returned a successful video-only result. If neither provider returns audio-only media, Swarlyx surfaces a clear resolution failure rather than silently playing a video stream. Swarlyx also observes player errors directly through its MediaController: refreshable failures trigger one fresh audio-only extraction, followed by bounded alternate-bitrate retries when another audio rendition is available.
- The target design is two top-level presentation roots with independent back stacks and presentation state, controlled by a persistent VidxSrot ⇄ Swarlyx transform action. Both roots attach to the same service-owned MediaSession. Stream changes must capture the live controller playhead and play intent, then resolve/replace only when the requested rendition type requires it.
- Modules: `:app`, `:core:model`, `:core:network`, `:core:extractor`, `:core:player`, `:core:database`, `:core:community`, `:feature:home`, `:feature:watch`.
- `:core:extractor` uses NewPipeExtractor v0.27.1 and retains the existing yt-dlp Android fallback.
- `YouTubeMusicRepository` provides real YouTube Music song, music-video, artist, album and playlist search, artist-channel catalogue loading and playlist-track loading with continuation pages.
- Audio entities and queue policy live in `:core:model`; `AudioQueuePolicy` implements repeat-one/all/off, shuffle-order navigation and previous-track restart behaviour.
- Room is now schema version 5. Swarlyx has separate saved-track, audio-queue, audio-history, playlist and playlist-track tables, with non-destructive migrations through v5.
- `VidXtubePlaybackService` remains the only ExoPlayer/MediaSession owner. Audio-only mode uses the extractor's audio resource; the service attaches Android audio effects to the active audio session only while audio mode is active.
- `SwarlyxScreen` attaches through MediaController. It does not create a second player.

## Swarlyx functionality currently present in source (not yet fully device-verified)

### Discovery and catalogue

- Song, artist, album and playlist search through NewPipeExtractor's YouTube Music filters.
- Artist detail/catalogue loading from the artist's actual YouTube channel tabs.
- Album/playlist opening into real playable track lists.
- Continuation paging and explicit loading/error/empty states.
- Artwork loaded from real extractor metadata with an in-memory cache and bounded response handling.

### Playback and queue

- True audio-only playback using audio stream variants; canonical YouTube identity is retained for re-resolution.
- One shared Media3 player and MediaSession for video and audio.
- Transformation between video and audio-only stream modes, preserving position where possible.
- Now Playing with artwork, seek, previous, next and play/pause.
- Separate persistent Swarlyx queue; queue add/remove actions update the active audio autoplay state without changing the VidxSrot video queue.
- Audio repeat Off/All/One and deterministic shuffle order, persisted independently.
- Background playback and system media controls continue to use the existing MediaSession service.

### Personal library

- Device-local saved tracks.
- User-created audio playlists with create, add, remove and play.
- Device-local listening history recorded on media transitions, with an explicit clear-history action.
- Queue, library, history and playlists use separate Room tables. Expiring media URLs are not persisted.

### Lyrics and sound

- User-initiated LRCLIB lookup using track title, artist and duration. No account identifier or listening history is sent.
- LRC timestamp parsing, synced-line highlighting and automatic scrolling; plain lyrics are clearly shown as unsynced.
- Device-backed sound presets using Android Equalizer, BassBoost and Virtualizer when available.
- Custom five-band EQ with bounded gains. Unsupported OEM effects fail closed without stopping playback.
- Sound effects are attached to the active audio session and released when audio mode ends or the service releases the player.

## Known boundaries — not yet complete

These are not represented as shipped functionality:

- Gapless transition and crossfade between separately resolved YouTube streams.
- Word-level karaoke timing, dual-language transliteration and lyric meaning overlays.
- Podcast chapter navigation, silence skipping and transcript scrubbing.
- Listen Together, DJ mixing and song recognition.
- Local tempo/mood recommendation engine.
- Full physical-device validation of audio routing, Bluetooth/headset controls, notification restoration, mode transitions, OEM DSP availability and process-death recovery on the Swarlyx branch.

No offline downloads, Spotify integration, fake catalogues or fabricated AI insights are part of this scope.

## Validation status

- Historical CI baseline: commit `2bcd4725302f94064fae4ddf0e0022fa27c93221` passed unit tests, Android lint, debug APK build/verification and unsigned release APK build/verification. This is not validation of the current branch head.
- Current branch head `9f8907add01163677d03cb959675c98f37ed5493` has source-integrity checks passing in both push and pull-request workflows; unit tests are still running. Do not infer a green build until all jobs finish.
- Unit tests cover audio queue policy and LRC parsing.
- Room migration instrumentation coverage, extractor live-network behaviour and physical-device playback checks remain separate validation tasks.
- A green CI build does not replace physical-device testing. The unsigned release artifact remains unsigned for the user to sign privately.

## Acceptance criteria

- VidxSrot video workflows, queue and autoplay remain independent from Swarlyx.
- Swarlyx discovery returns only genuine YouTube-derived results.
- Selecting a track resolves an actual audio-only stream through the shared service.
- Switching modes must preserve the current item and live playback position where possible; this is an acceptance requirement and is not yet considered complete.
- Audio queue, library, history and playlists remain separate from video state and survive normal app restarts/upgrades.
- Android sound effects degrade safely on devices that do not expose a requested effect.
- Tests, lint, debug and unsigned release verification pass on the latest branch head.
- Physical-device checks are recorded before calling the feature production-ready.

## Scope boundary

Swarlyx is a YouTube-powered audio experience, not a licensed Spotify clone. It does not promise offline downloads, paid-subscription entitlements, unrestricted catalogue access or guaranteed availability of every YouTube item. Any expansion beyond YouTube requires a separate product and legal/technical review.
