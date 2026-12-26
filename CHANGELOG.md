## Consolidated Swarlyx engineering batch — 2026-12-26

- Reorganized the Swarlyx library into independent Songs, Artists and cached Lyrics views. Cached-lyrics search no longer hides saved-song filtering, sorting or library management.
- Added derived artist collections from locally saved artist metadata, with direct navigation into the filtered saved-song list; no album metadata or separate album database is fabricated.
- Retained confirmed library clearing semantics: only saved songs are removed; playlists and listening history remain intact.
- Audited the shared Media3 playback/session handoff, staged successor lifecycle, recovery budget, checkpoint identity and play/pause intent. Existing unit tests remain the automated policy boundary; true gapless playback is not claimed.
- Audited lyrics provider ordering, recording match validation, local cache/FTS search and romanization. No new scraping, account-token integration or unsupported lyrics source was added.
- Final validation is recorded only after both GitHub Actions workflows pass on the exact final commit. Device-only extraction, audio, Bluetooth, PiP, OEM DSP and process-death checks remain release gates.

## Swarlyx premium sound refinement — 2026-12-25

- Added Podcast, Classical, Electronic and Night sound profiles to the ten-band audio engine.
- Added a one-tap custom EQ band reset that persists the flat custom curve through the shared playback service.
- Expanded preset identity and curve tests and added source guards for the new controls.
- Profiles remain optional device DSP effects; OEM support varies and no AutoEQ/headphone calibration is claimed.

## Swarlyx verified audio identity — 2026-12-25
- Added a pure audio-recording match policy between YouTube Music catalogue selection and fresh stream extraction.
- Rejects canonical video-ID, normalized title and known artist mismatches before any audio-only stream is accepted.
- Enforces the blueprint's inclusive ±5-second duration tolerance when both durations are available; missing optional metadata is tolerated.
- Rejected tracks use the existing bounded unavailable-track handling and preserve Swarlyx/VidxSrot queue isolation.
- Added unit tests for duration boundaries, recording identity, title/artist mismatch, YouTube Topic suffix normalization and absent metadata.

# Changelog

## Swarlyx offline lyrics cache and persistent sync — 2026-12-25
- Added a Room-backed lyrics cache keyed by canonical YouTube video ID, storing provider text and source metadata rather than expiring stream URLs.
- Swarlyx restores cached lyrics immediately and refreshes from the provider when connectivity is available; a failed refresh does not discard cached lyrics.
- Persisted each track's manual karaoke sync offset across shell changes and app restarts.
- Added Room migration 5→6 without destructive fallback and tests confirming cached enhanced LRC preserves genuine word timing while plain lyrics remain untimed.
- Full-text lyric search remains a separate follow-up; this batch delivers offline retrieval and durable sync calibration, not FTS.

## Swarlyx brand identity — 2026-12-25
- Selected the final Swarlyx tagline: **“Your Sound. Your World. Unbound.”**
- Applied it to the Swarlyx music-shell masthead and About screen, and recorded it in the product architecture document.
- Kept the VidxSrot : Peak tagline unchanged.

## Mini-player playhead continuity — 2026-12-25
- When the floating mini-player is tapped to expand, capture the live position and playWhenReady intent directly from its connected MediaController before the mini-player leaves composition.
- Restore that live playhead into the watch-page state and mark the surface as an attachment to the existing service-owned session, preventing a stale UI checkpoint from being treated as a new playback start position.
- Preserve the current play/pause indicator during the transition; the service-owned player remains the playback owner and is not intentionally restarted on expansion.
- Added source-integrity assertions for the live-position handoff. Actual gesture/reopen continuity still requires Android device verification.

## Swarlyx shared playback coordinator — 2026-12-25
- Moved the Media3 play command out of the video-only `PlayerSurface` and into the app-level playback coordinator, so audio selections can reach the service even when the video surface is intentionally absent.
- Kept the video surface responsible for rendering and controller attachment, not for owning whether a selected item starts playback.
- Added source-integrity checks that require the shared coordinator path and prevent the video surface call site from starting a duplicate command.
- Renamed the draft PR to **VidxSrot ⇄ Swarlyx** and clarified the two-personality product requirements. Full UI transformation and end-to-end device playback validation remain in progress.

## Swarlyx queue durability — 2026-12-25
- Fixed sticky playback-service recovery to preserve the checkpointed `playWhenReady` intent. A session the viewer deliberately paused now remains paused after process/service recreation instead of being silently resumed.
- Made playlist append ordering transactional: allocating the next sort position and inserting a track now share one Room transaction, preventing concurrent additions from colliding on the unique playlist/order index.
- Added an atomic create-playlist-with-first-track operation, with visible error handling for failed playlist additions and creation.
- Added source-integrity assertions for both transactional DAO operations and their Swarlyx call sites.
- Serialized Swarlyx enqueue, play-selection and removal read-modify-write operations with one screen-scoped mutex, and made removal read the latest persisted queue rather than a potentially stale UI snapshot.
- Added guarded error reporting for queue enqueue/removal failures and source checks for all three serialized mutation paths.

- Made track selection wait for the Room queue replacement to commit before starting playback, so a fast process death cannot restore the previous queue while the newly selected track is already playing.
- Queue-save failures now remain visible in the Swarlyx screen and do not silently start playback with stale persisted queue state; coroutine cancellation is still propagated.

## Rendition selector and watch-page refinement — 2026-12-24

- Replaced two-column quality chips with full-width selectable rendition rows. Resolution is visually primary; frame rate, delivery protocol, separate-audio status and codec are secondary metadata.
- Reduced the creator row's vertical weight by removing its redundant card wrapper and tightening the subscription action.
- Collapsed the detailed manual queue by default; the watch page now shows a compact Up next summary and autoplay control, with reorder/remove actions available when the viewer opens the queue.
- Reduced fullscreen control chrome to an icon action and moved chapter navigation into the Playback settings sheet.
- Bumped app version to 1.0.2-peak (versionCode 5) while preserving application ID app.vidxtube.

## Video-first player and single-surface PiP correction — 2026-12-24

- Removed the second PiP Activity and enter Android PiP directly from the existing watch Activity, retaining the service-owned MediaController and its attached video surface.
- Kept the watch Activity's PiP-mode chrome suppression, so the native PiP window contains the existing 16:9 video rather than a duplicate app screen.
- Replaced the tall playback dock with a compact timeline and transport row; secondary chapter/caption controls remain accessible through settings.
- Automated source checks now reject reintroduction of a second registered PiP Activity and require the single-Activity PiP path.
- Physical-device PiP rendering and stream playback still require target-device verification.

## Focused watch and player UX — 2026-12-23

- Removed redundant watch-mode chrome and labels; the video gets more screen space and the in-player X remains the close affordance.
- Rebuilt player settings as a compact Playback / Captions / Enhance control centre with quality and speed chips, subtitle language/appearance controls and expandable SponsorBlock categories.
- English captions are the default when available, unless the viewer has saved another language or explicitly turned captions off.
- Changed both main and floating Media3 surfaces to SurfaceView for the PiP video composition path; device confirmation remains necessary.
- Made the floating mini-player freely draggable across the app's usable content bounds rather than snapping between two corners.
- Persisted the search query and open state, restored search results after activity recreation and returned to the search beneath the floating mini-player after PiP; search order is Videos, Playlists, Channels.

## Ultra Pro Max player interaction pass — 2026-12-23

- Reworked the playback dock with a compact two-row layout, violet accent, rounded translucent surface and animated control transitions.
- Added a dedicated scrollable player-settings sheet for playback speed, caption language, high-contrast captions and subtitle sizing; settings persist through the existing preference store.
- Made the displayed real related-video recommendations the Up Next sequence, filtering the current video and duplicate IDs before playback.
- Prevented an empty/exhausted recommendation rail from silently reverting to the original search or playlist sequence; a manually queued item can still play next.

- Added auto-hiding playback controls: while playing, the timeline and transport/settings overlays fade out after 4.5 seconds; tapping the video restores them, and pausing keeps controls visible.
- Kept fullscreen, caption, chapter, seek, speed and hold-to-2× controls available through the same player surface; mini-player remains attached to the service-owned MediaController.
- Added source-integrity assertions for the new control visibility and auto-hide behavior. CI and device validation are tracked separately.

## Premium Home and watch experience — 2026-12-23

- Replaced the Home feed's generic play-icon placeholder with thumbnail-led 16:9 video cards using the user's real cached subscription-feed entries.
- Added creator identity and source publication date to each Home card; no synthetic views, comments or ranking metadata are introduced.
- Added a bounded in-memory thumbnail cache and guarded HTTP loading with timeouts and cancellation propagation.
- Preserved the current visible feed ordering when a Home card starts playback, so the existing autoplay-next policy continues to follow the displayed list.
- Extracted the watch-page creator identity/subscribe row into a reusable feature component. Device-level visual and playback validation remains outstanding.

## Batch 5 — Final hardening and release preparation — 2026-12-23

- Corrected Termux build guidance to require Android SDK Platform 37.1 and Build Tools 37.0.0, matching the actual compile SDK; targetSdk remains 36.
- Added the isolated `:core:sabr` UMP framing module and its bounded decoder/tests to project structure and source-integrity checks. This remains protocol groundwork, not SABR playback support.
- Enabled source structure/security checks in CI before Gradle tests and lint.
- Added a retained release runtime dependency-graph artifact for compliance review; it is explicitly not represented as a complete SBOM.
- Kept Gradle dependency metadata verification enabled and documented the two narrowly scoped trusted-artifact exceptions.
- Preserved unsigned release output and explicit physical-device, native-runtime, license/SBOM and signing gates.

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


### Playback checkpoint lifecycle durability
- Flush the live playback position and playWhenReady synchronously when the task is removed, rather than relying on the two-second checkpoint ticker's previous write.
- Flush once more before service teardown releases ExoPlayer, while keeping periodic checkpoint writes asynchronous.
- This closes the short lifecycle window where a swipe-away or service teardown could otherwise restore an older resume position or stale play/pause intent.


### Restored playback experience consistency
- Rehydrate audio-only versus video experience from the active MediaSession item's service-owned extras when reconnecting after Activity/process recreation.
- Keep the saved UI preference as a compatibility fallback when older sessions have no experience metadata.
- This prevents a restored audio-only stream from being rebound using a stale video-mode preference (or vice versa), while preserving the existing queue and resume checkpoint.

### Playback recovery — explicit resume position
- Stream refresh now treats the position captured by the failing player as authoritative, even when the replacement stream keeps the same YouTube media ID.
- The playback service no longer substitutes a potentially reset ExoPlayer position after an expired URL failure.
- The checkpoint recipe is written with the exact replacement position before the new media source is prepared, closing the short crash window before the periodic checkpoint ticker runs.
- Source-only checks guard the explicit-position path and reject reintroduction of the stale same-media-ID position override.
