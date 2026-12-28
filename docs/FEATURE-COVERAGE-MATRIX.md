# Morphe-to-VidXtube feature coverage matrix

Static findings are based on the supplied Morphe APK. Coverage below describes this VidXtube source package; it is not a runtime pass report.

| Morphe subsystem found in APK | VidXtube reconstruction in this package | Coverage status |
|---|---|---|
| Progressive / adaptive video quality UI | Actual NewPipe and yt-dlp formats, resolution, bitrate, codec, FPS and MIME metadata | Implemented in source; device verification pending |
| Separate video/audio streams | NewPipe video-only + best audio pairing, yt-dlp format pairing, Media3 `MergingMediaSource` | Implemented in source; codec/sync/seek testing pending |
| HLS | Media3 HLS source path | Implemented in source; runtime testing pending |
| Audio-only playback | Audio renditions exposed as explicit audio-only quality choices | Implemented in source; UX/device testing pending |
| Native queue / add-to-queue | Local queue, add, remove, reorder, play-next, automatic next and Room persistence | Implemented in source; migration/process-death testing pending |
| Queue undo / native playlist navigation / Shorts queue | Not reconstructed | Not implemented |
| Minimal and draggable mini-player | Watch curtain collapse, anchored mini-player, play/pause and stop | Partial; advanced glass/docking/fling/side-snap not implemented |
| PiP actions | Android PiP entry/restore source wiring | Partial; custom action buttons and device verification pending |
| Background player / notification | Service-owned Media3 player and MediaSession | Implemented in source; notification/task-removal tests pending |
| Playback speed | Media3 native controller settings | Basic platform UI only; custom speed presets/gestures not implemented |
| Hold/swipe gesture controller | Double-tap seeking, transient 2× hold warp, left/right vertical brightness/volume gestures, cancellation restoration and gesture-policy tests | Implemented in source; physical-device ergonomics and conflict validation pending |
| Captions | NewPipe VTT/SRT/TTML subtitle tracks, persistent language/size/high-contrast controls, bounded transcript fetch and clipboard export | Single active subtitle track; bilingual simultaneous captions and advanced per-language styling remain unimplemented |
| SponsorBlock auto skip | Exact-video hash-prefix filtering, skip-action/range validation, persisted enable switch and per-category preferences, service-owned skip ticker, category-coloured seek-timeline ranges, explicit up/down voting for loaded segments using a locally stored anonymous voter ID | Auto-skip, category preferences, timeline markers and explicit up/down voting implemented in source; timeline range normalization rejects invalid/out-of-duration segments and is unit-tested; explicit segment submission and category correction voting are implemented in source |
| DeArrow title and thumbnail | Community title selection plus timestamp-based DeArrow thumbnail retrieval in the watch page | Watch-page title replacement, candidate title/thumbnail voting, title submission and timestamp-thumbnail submission implemented; feed-wide application remains unimplemented; watch-page thumbnail preview rendering and bounded retry are implemented |
| Return YouTube Dislike | Likes, dislikes and computed like-ratio display | Read-only stats and like-ratio display implemented; voting remains unimplemented |
| Related videos | NewPipe related items mapped to watch-page recommendations | Implemented in source; upstream availability varies |
| Channel uploads / subscriptions | Public RSS subscriptions and manual feed refresh | Implemented in source; WorkManager background refresh not implemented |
| Personalized home feed | Topic discovery and search; no private YouTube ranking | Not equivalent to YouTube personalized feed |
| Feed thumbnail scrubbing / chapter preview | Not reconstructed | Not implemented |
| Channel search and pages | Dedicated channel search with continuation; full channel metadata, avatar/banner, Videos/Shorts/Live/Playlists/About/Community tabs, tab paging and RSS fallback | Public channel tabs and videos/playlists implemented where NewPipe exposes them; Community posts are not exposed by the public extractor |
| Casting | No casting subsystem | Not implemented |
| Comments / Niconico overlay | No comments client or overlay | Not implemented |
| Local library / playlists | Saved, history/resume, create/add/browse/play playlists | Implemented in source; full backup/restore not implemented |

## Priority for future work

1. Compile and validate the stream pipeline on the target device before adding more player features.
2. Finish SponsorBlock preferences and feedback actions; then DeArrow thumbnail pipeline and RYD voting.
3. Continue the Cinema Player pass with accessible chapter/caption discovery and device-level playback validation; core caption styling and cinema gestures are already implemented.
4. Add channel pages, channel search and broader discovery/feed paging.
5. Evaluate casting and advanced feed/Shorts features as independent modules.


## Batch 4 experience upgrades

- Channel results now open a richer YouTube channel profile with channel metadata, description, avatar/banner and extractor-provided tabs. Videos, Shorts, Live and Playlists tabs load page-by-page; playlist entries open in the existing playlist browser. RSS remains a fallback when channel-tab extraction is unavailable.
- Caption tracks can be fetched with a strict 3 MiB response limit and exported as readable text to the device clipboard. VTT, SRT and TTML parsing have unit coverage; the export action uses the first available caption track.
- Search, playlist and channel continuations remain opaque and are only requested when the user asks for another page. The app does not claim access to personalized or private YouTube feeds.


## Cinema Player validation update

- The seek timeline overlays category-coloured SponsorBlock ranges and chapter-start markers without replacing the interactive Media3 seek slider. Segment ranges are normalized against the actual media duration; malformed, non-finite, empty and wholly out-of-range segments are omitted, while segments extending beyond the end are clipped.
- Unit coverage verifies SponsorBlock normalization, end clipping, invalid/out-of-bounds rejection and chapter-marker normalization. Existing auto-skip remains service-owned and independent of the timeline visualization.
- Current cinema gestures include double-tap ±10-second seeking, transient press-and-hold 2× playback with prior-speed restoration, and left/right vertical brightness/volume adjustment. Device-specific gesture ergonomics and lifecycle behaviour still require physical-device validation.

- Chapter markers are derived from extractor-provided chapter start times and rendered as compact lavender ticks; the existing chapter list remains available in player settings for named, direct seeking.



- Brightness gesture state is restored when the cinema player is explicitly dismissed, as well as when the Activity finishes or is destroyed; ordinary backgrounding and PiP transitions retain the active session without forcing a brightness reset.

### Cinema caption selection validation

- Saved caption language restoration is case-insensitive and falls back to English, then the first available language.
- Explicit caption-off preference is preserved.
- Duplicate language tags are collapsed with manual tracks preferred over auto-generated duplicates; auto-generated options are labelled in the player.
- `CaptionTrackSelectorTest` covers defaults, saved preferences, empty inputs, duplicate handling, and generated-track labels.


### Cinema Player hardening batch

- Vertical gesture classification is centralized and tested: left-side brightness and right-side volume gestures require clear vertical intent and reject tap/horizontal movement or invalid geometry. Existing hold-warp cancellation and controller-disposal restoration remain in place.
- Chapter metadata is filtered against the known media duration before display or seeking. The chapter panel highlights the chapter containing the current playback position, and chapter seeks use a bounded validated target.
- Quality selection and recovery now reject blank-URL, audio-only, unknown-height, and sub-144p renditions as video choices. Auto still prefers adaptive DASH, then HLS, then the highest valid fixed rendition; fallback candidates are restricted to valid video renditions.
- New unit coverage exercises gesture classification, chapter boundaries/active chapter selection, and invalid stream rejection. Runtime playback, signed-URL refresh and A/V sync still require device-level verification.


### Playback continuity and recovery integration

- Manual quality changes now capture the live MediaController position and `playWhenReady` intent at the moment the user selects a rendition. The replacement stream starts from that position and preserves pause/play state instead of unconditionally resuming.
- Manual quality replacements continue through the shared playback coordinator with the canonical watch URL, selected video height, separate audio MIME type, and bitrate metadata, keeping the service's bounded fresh-extraction recovery recipe available.
- Service-side recovery re-reads the current position and play intent immediately before replacing the failed source, so a seek or pause made while extraction is in flight is not overwritten by the older error-time snapshot. If the player has reset to IDLE, recovery falls back to the position captured when the error occurred.
- Caption language remains preference-backed and is reapplied to each newly attached controller; playback speed is likewise restored from the saved preference. Actual signed-URL expiry, device decoder behaviour, and caption availability remain device/runtime validation items.


### Consolidated playback continuity and caption recovery

- Service recovery now uses one pure continuity snapshot taken immediately before source replacement. It clamps the live playhead to a valid non-negative position and preserves the current `playWhenReady` user intent, including a pause made while extraction is running.
- Recovery application is guarded by request generation, current media identity and the active player instance both after extraction and after media-source construction. A stale extraction cannot replace a newer media item or a superseding recovery.
- Refreshed caption tracks replace the previous transient caption recipe when the extractor returns tracks. If a refresh temporarily returns no caption tracks, the previous subtitle configurations are retained instead of silently dropping captions. The saved language/off preference remains owned by DataStore and is reapplied by the player surface on controller/stream reconnection.
- New `PlaybackContinuityPolicyTest` coverage verifies playhead clamping, paused/playing intent preservation, stale-generation/media/player rejection, refreshed-caption preference and empty-refresh caption retention.
- Quality changes continue to capture the live controller position and play intent; stream replacement retains the existing separate audio URL/MIME/header pairing. The service recovery budget remains bounded to one fresh extraction and two alternate-rendition attempts.
- CI can validate policy and compilation, but signed-URL expiry, real decoder/A/V synchronisation, subtitle rendering and controller reconnection still require physical-device playback checks.


### Sprint 9 — local discovery feed

- Home now offers **Latest**, **Unwatched** and **Mix channels** ordering over the device's cached public subscription RSS feed.
- Unwatched filtering reads only the existing local watch-history table. The app does not upload viewing history or claim to reproduce YouTube's private recommendation ranking.
- Feed ordering is a pure, deterministic core-model policy with unit coverage for duplicate IDs, date ordering, watched filtering, creator interleaving and missing timestamps.
- Explore topic chips now fetch real public NewPipe video results inline, with explicit continuation paging, refresh, loading, empty and recoverable error states; no personalized/trending ranking is claimed.
