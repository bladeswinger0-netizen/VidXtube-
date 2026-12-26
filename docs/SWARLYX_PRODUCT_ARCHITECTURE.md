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
- VidxSrot and Swarlyx now compose as mutually exclusive top-level shell roots, each with its own Scaffold and `SaveableStateHolder` namespace (`vidxsrot` and `swarlyx`). The persistent transformation control switches between those roots without nesting Swarlyx inside the VidxSrot Scaffold. Both roots attach to the same service-owned MediaSession; neither creates a second player. Swarlyx retains its own in-shell BackHandler for Now Playing, lyrics, playlist detail, artist detail, collection/album detail and its Discover/Library/Queue/History/Playlists sections. This is an independent shell composition boundary with a dedicated saveable typed route stack for Discover, Library, Queue, History, Playlists, playlist detail, artist detail, collection detail, Now Playing and immersive lyrics. Detail identifiers and artist/collection metadata are saved independently so those destinations can be reconstructed after Activity recreation. VidxSrot's destination remains Activity-level. Stream changes capture the playback snapshot and resolve/replace only when the requested rendition type requires it.
- Modules: `:app`, `:core:model`, `:core:network`, `:core:extractor`, `:core:player`, `:core:database`, `:core:community`, `:feature:home`, `:feature:watch`.
- `:core:extractor` uses NewPipeExtractor v0.27.1 and retains the existing yt-dlp Android fallback.
- Swarlyx calls catalogue operations through the provider-neutral `MusicSourceGateway` and `MusicCatalogueProvider` contract. The current adapter is `YouTubeMusicRepository` (`youtube_music`); it provides real YouTube Music song, music-video, artist, album and playlist search, artist-channel catalogue loading and playlist-track loading with continuation pages. The gateway is an architectural seam, not a claim that multiple providers or automatic catalogue failover are already available.
- Audio entities and queue policy live in `:core:model`; `AudioQueuePolicy` implements repeat-one/all/off, shuffle-order navigation and previous-track restart behaviour.
- Room is schema version 7. Swarlyx has separate saved-track, audio-queue, audio-history, playlist and playlist-track tables plus a device-local lyrics cache and FTS4 lyric-line index. Registered migrations cover the supported schema path through v7.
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

- Automatic lyrics lookup uses LRCLIB exact/search, Better Lyrics (including TTML/QRC/KuGou-backed results), LyricsPlus word-timed results and Lyrics.ovh plain-text fallback. Results are matched to the requested recording, ranked by timing quality, and cached locally by canonical video ID; per-track sync offsets persist in Room. No account identifier or listening history is sent.
- LRC timestamp parsing, synced-line highlighting and automatic scrolling in Now Playing; plain lyrics are clearly shown as unsynced.
- Full-screen immersive karaoke presentation with a 20 Hz shared Media3 playhead, word highlighting when provider word timestamps exist, tap-to-seek timed lines, scroll-aware auto-follow, and per-track sync offset in 50 ms steps. The offset is stored in the Room lyrics-cache row by canonical media ID and restored with cached lyrics; it is a presentation adjustment and never rewrites provider timestamps.
- Device-backed sound presets using Android Equalizer, BassBoost and Virtualizer when available.
- Custom five-band EQ with bounded gains. Unsupported OEM effects fail closed without stopping playback.
- Sound effects are attached to the active audio session and released when audio mode ends or the service releases the player.

## Audio extraction health gate — implemented

- Swarlyx filters extracted audio candidates before Media3 selection: HTTPS URL, valid host, no embedded credentials, audio MIME when provided, no merged secondary-audio URL, and de-duplication by URL.
- Missing optional MIME/bitrate metadata remains tolerated; no fixed CDN host allowlist is used because legitimate YouTube delivery hosts can vary.
- The gate does not probe stream URLs in advance (which could consume expiring signed URLs); actual transport failures continue through the existing refresh and bounded alternate-rendition recovery.
- Five policy tests cover accepted HTTPS streams, insecure/malformed URLs, MIME/source mismatches, duplicate URLs, missing metadata, credentials and localhost.

## Playback intelligence — implemented

- While Swarlyx is actively playing, the coordinator opportunistically resolves only the immediate next audio-queue item, with a 15-second bound. It caches one verified result in memory only; no expiring stream URL is written to Room or preferences.
- Prefetch uses the same ±5-second recording identity check and HTTPS/audio-only stream health gate as foreground playback. A stale result is discarded when the current track or queue order changes. A failed or timed-out prefetch is non-fatal; normal selection performs a fresh extraction.
- Unavailable-track skipping now tracks failures within the current automatic transition. It follows the validated shuffle order, wraps only for Repeat All, skips tracks already attempted in that transition, and terminates when no unfailed candidate remains instead of cycling forever through a broken queue.
- Queue policy tests cover repeat boundaries, shuffle validation, failed-track exclusion and all-unavailable termination. Video autoplay and its queue remain outside this audio-only prefetch path.

## Unified catalogue gateway — implemented

- Swarlyx UI now depends on `MusicSourceGateway`, not directly on a provider-specific repository.
- `MusicCatalogueProvider` defines provider-neutral song, artist, album, playlist, artist-track, playlist-track, radio and music-video operations, including continuation pages.
- `YouTubeMusicRepository` is the current concrete adapter and identifies itself as `youtube_music`. It remains the only configured catalogue provider; the gateway does not fabricate a second source or claim cross-provider fallback.
- Catalogue identity and playback extraction remain separate. Canonical catalogue models are returned; short-lived media stream URLs are resolved only at playback time.

## Verified audio identity gate — implemented

- Before Swarlyx accepts any freshly extracted audio-only rendition, `AudioTrackMatchPolicy` compares the selected catalogue item with the extractor's resolved metadata.
- Canonical YouTube video IDs must match; normalized titles must agree; artist/uploader names must agree when both are available (the common `- Topic` and `VEVO` suffixes are normalized).
- When both durations are known, a difference greater than five seconds is rejected. Exactly five seconds is accepted. Missing optional artist/duration metadata is tolerated rather than fabricated.
- Rejected matches enter the existing bounded unavailable-track/queue-skip path. The check runs only for Swarlyx audio-only resolution and does not alter VidxSrot video resolution.
- Unit coverage includes the inclusive five-second boundary, duration mismatch, ID/title/artist mismatch and missing metadata.

## Known boundaries — not yet complete

These are not represented as shipped functionality:

- Gapless transition and crossfade between separately resolved YouTube streams.
- SimpMusic and YouTube Music native lyrics integrations, simultaneous dual-language lyric presentation, lyric meaning overlays and automatic translation. Cached lyric-line FTS search and on-device romanization are implemented; word-level highlighting is shown only when a provider supplies real word timestamps.
- Podcast chapter navigation, silence skipping and transcript scrubbing.
- Listen Together, DJ mixing and song recognition.
- Local tempo/mood recommendation engine.
- Full physical-device validation of audio routing, Bluetooth/headset controls, notification restoration, mode transitions, OEM DSP availability and process-death recovery on the Swarlyx branch.

No offline downloads, Spotify integration, fake catalogues or fabricated AI insights are part of this scope.

## Navigation and recovery details

- Swarlyx queue restoration is observed from its persisted Room queue and handed back to the app-level playback coordinator when the screen is composed. This restores the audio queue after normal process recreation without copying it into the VidxSrot autoplay list.
- Swarlyx Back handling uses the typed route stack to unwind immersive lyrics, Now Playing, playlist detail, artist detail, collection/album detail and top-level sections in exact reverse navigation order. Artist and collection route payloads are saveable; catalogue detail contents are reloaded from YouTube Music after process recreation.
- `StreamErrorClassifier` recognizes expired/forbidden signed stream responses (403/410) and bounded transient transport/server failures. It does not treat ordinary non-refreshable 4xx responses as retryable.
- Recovery is intentionally bounded: one fresh extraction per current video ID, then at most two alternate rendition attempts (three recovery attempts total including refresh). VidxSrot selects a video rendition fallback; Swarlyx selects an audio-only bitrate fallback. Each replacement uses the failing player's captured position and current `playWhenReady` intent. Queue context is not reset during automatic refresh.
- These are source and CI guarantees. They do not prove that a real YouTube stream will resolve or play on every network/device.

## Validation status

- Historical validation notes in earlier sections describe earlier commits; the exact current branch-head status is recorded below.
- GitHub Actions push run `51937078669` and pull-request run `51937074105` both completed successfully on commit `3454b624041429475f76fcd8c63e43f527149f61`.
- The current branch-head workflows completed source-structure/security checks, `testDebugUnitTest`, Android lint, consolidated source archive creation, debug APK assembly/verification, unsigned release APK assembly/verification, APK structural inventory and release dependency graph capture. Both runs completed all 27 job steps successfully.
- The release APK inventory reports application ID `app.vidxtube`, version code `9`, version name `1.0.6-peak`, 644 ZIP entries, no duplicate paths and a successful ZIP CRC check. It contains native libraries for arm64-v8a, armeabi-v7a, x86 and x86_64. Inventory is structural only, not an SBOM or license-compliance determination.
- Exact-head APK SHA-256 values: debug `0e453a26681175ec750b20626da670ff73bb74eb63227f0809310c4648930490`; unsigned release `cc41ae8109d3ab4c7d48d10149a01b08a5a70f2bb233b302ab978207ccf517ef`. The debug APK is the installable test build; the release APK is unsigned and requires the owner's private signing process before normal distribution.
- Unit tests and CI do not replace device testing. No physical-device verification has been performed in this workflow. Actual playback, YouTube extraction, audio routing, Bluetooth/headset controls, PiP video surface, notification restoration, mode transitions, process-death recovery and OEM DSP availability still require testing on a real Android device.
- The app has not been declared production-ready. PR #5 remains open and draft; it has not been merged. PR #4 remains untouched.
## Acceptance criteria

- VidxSrot video workflows, queue and autoplay remain independent from Swarlyx.
- Swarlyx discovery returns only genuine YouTube-derived results.
- Selecting a track resolves an actual audio-only stream through the shared service.
- Switching modes must preserve the current item and live playback position where possible; source-level handoff and recovery policies are implemented, but physical-device acceptance remains outstanding.
- Audio queue, library, history and playlists remain separate from video state and survive normal app restarts/upgrades.
- Android sound effects degrade safely on devices that do not expose a requested effect.
- Tests, lint, debug and unsigned release verification pass on the latest branch head.
- Physical-device checks are recorded before calling the feature production-ready.

## Scope boundary

Swarlyx is a YouTube-powered audio experience, not a licensed Spotify clone. It does not promise offline downloads, paid-subscription entitlements, unrestricted catalogue access or guaranteed availability of every YouTube item. Any expansion beyond YouTube requires a separate product and legal/technical review.


## Premium sound profiles — implemented

- Added four additional ten-band profiles: Podcast (speech presence), Classical (gentle broad lift), Electronic (low/high contour), and Night (subtle low-frequency support without a bass-boost effect).
- Presets remain ordinary Android audio-session DSP settings. OEMs may omit or limit Equalizer/BassBoost/Virtualizer effects; playback continues if an effect cannot be created or applied.
- Custom EQ now exposes a one-tap RESET BANDS action that writes a flat ten-band custom curve through the existing playback command path. It does not silently switch profiles or change the preamp.
- Unit tests verify stable profile lookup, distinct curves, ten-band shape and conservative gain bounds. No headphone measurement, AutoEQ database or room correction is claimed.

## Swarlyx navigation state

The Swarlyx shell stores Discover, Library, Queue, History, Playlists, playlist detail, artist detail, collection detail, Now Playing and immersive lyrics in one typed, saveable route stack. Top-level selection creates a predictable Discover-rooted stack; nested destinations are pushed above the selected section and Back pops exactly one route. Playlist IDs, artist metadata and collection metadata are saved so detail routes can be reconstructed after Activity recreation.

Personality transformation handoff now receives the shared MediaController playhead and play intent on a 100 ms cadence (10 Hz), reducing the age of the captured resume point. This is a tighter snapshot window, not a claim of a mathematically atomic player transaction; device-level rapid-switch validation remains outstanding.


## Finalization audit — 2026-12-25

- The Swarlyx route stack now represents all ten in-shell destinations: Discover, Library, Queue, History, Playlists, playlist detail, artist detail, collection detail, Now Playing and immersive lyrics. Back pops the exact parent route; route and detail identity state are saveable.
- The shell roots remain separate and mutually exclusive, with a shared service-owned Media3 player/MediaSession. Playback snapshot reporting is sampled at 100 ms while Swarlyx is active; this narrows but does not eliminate handoff timing races.
- Lyrics text is persisted in Room by canonical media ID. Per-track sync offsets are also persisted in the same cache row and restored when cached lyrics are opened.
- The branch head `be543226b885efd38b61f62ad02aa1beef8c6adb` passed both GitHub Actions workflows: push run `51786780824` and pull-request run `51786787601`. Each completed all 27 job steps successfully.
- Remaining blueprint gaps are explicitly not claimed complete: expanded lyrics providers and transliteration/FTS; offline audio caching/downloads; true crossfade/gapless transitions; AutoEQ/advanced DSP and AGSL visualizers; playlist import; podcast tooling; Android Auto/Wear OS/widgets; and device-level validation. Some are intentionally excluded from the YouTube-only/privacy-preserving scope unless separately approved.
- CI verifies source/build/test/lint/artifact integrity, not live YouTube extraction, actual audio quality, OEM audio effects, Bluetooth routing, notification restoration or process-death behavior. Those require a physical Android device.
