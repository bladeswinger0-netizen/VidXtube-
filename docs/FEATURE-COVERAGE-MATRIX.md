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
| Hold/swipe gesture controller | No equivalent custom overlay yet | Not implemented |
| Captions | NewPipe VTT/SRT/TTML subtitle tracks, persistent language/size/high-contrast controls, bounded transcript fetch and clipboard export | Single active subtitle track; bilingual simultaneous captions and advanced per-language styling remain unimplemented |
| SponsorBlock auto skip | Exact-video hash-prefix filtering, skip-action/range validation, persisted enable switch and per-category preferences, service-owned skip ticker | Core controls and category preferences implemented; voting, segment submission and timeline markers remain unimplemented |
| DeArrow title and thumbnail | Community title selection plus timestamp-based DeArrow thumbnail retrieval in the watch page | Title and thumbnail replacement implemented; candidate voting, retry/backoff and advanced quality selection remain unimplemented |
| Return YouTube Dislike | Likes, dislikes and computed like-ratio display | Read-only stats implemented; voting remains unimplemented |
| Related videos | NewPipe related items mapped to watch-page recommendations | Implemented in source; upstream availability varies |
| Channel uploads / subscriptions | Public RSS subscriptions and manual feed refresh | Implemented in source; WorkManager background refresh not implemented |
| Personalized home feed | Topic discovery and search; no private YouTube ranking | Not equivalent to YouTube personalized feed |
| Feed thumbnail scrubbing / chapter preview | Not reconstructed | Not implemented |
| Channel search and pages | Dedicated channel search with continuation; full channel metadata, avatar/banner, Videos/Shorts/Live/Playlists/About/Community tabs, tab paging and RSS fallback | Public channel tabs and videos/playlists implemented where NewPipe exposes them; Community posts are not exposed by the public extractor |
| Casting | No casting subsystem | Not implemented |
| Comments / Niconico overlay | No comments client or overlay | Not implemented |
| Local library / playlists | Saved songs with search/sort/remove/clear, derived artist collections, cached-lyrics search, playlist create/rename/reorder/remove and history | Implemented in source; saved album grouping and full backup/restore not implemented |

## Priority for future work

1. Compile and validate the stream pipeline on the target device before adding more player features.
2. Finish SponsorBlock preferences and feedback actions; then DeArrow thumbnail pipeline and RYD voting.
3. Add custom caption settings and playback gesture controls.
4. Add channel pages, channel search and broader discovery/feed paging.
5. Evaluate casting and advanced feed/Shorts features as independent modules.


## Batch 4 experience upgrades

- Channel results now open a richer YouTube channel profile with channel metadata, description, avatar/banner and extractor-provided tabs. Videos, Shorts, Live and Playlists tabs load page-by-page; playlist entries open in the existing playlist browser. RSS remains a fallback when channel-tab extraction is unavailable.
- Caption tracks can be fetched with a strict 3 MiB response limit and exported as readable text to the device clipboard. VTT, SRT and TTML parsing have unit coverage; the export action uses the first available caption track.
- Search, playlist and channel continuations remain opaque and are only requested when the user asks for another page. The app does not claim access to personalized or private YouTube feeds.


## Swarlyx library and playback coverage — 2026-12-26

- Library navigation now separates **Songs**, **Artists** and **Lyrics** so cached-lyrics search no longer hides the saved-song filter and sort controls.
- Artist collections are derived from saved-track artist metadata and open a filtered song view; this is not a separate persisted artist/album catalogue.
- Saved songs support title/artist filtering, recent/title/artist sorting, individual removal and confirmed clear-all. Playlist and history data are not deleted by the saved-library clear operation.
- Queue order and playlist-track order are persisted independently. Playlist rename/delete and transactional track replacement are wired to Room.
- Playback review confirms one service-owned Media3 player/session, transient signed stream recipes, canonical-ID checkpoints, staged successor transitions, bounded recovery and explicit play/pause intent restoration. This does not claim true gapless playback.
- Lyrics review confirms provider quality selection (word-synced, line-synced, plain), recording-match checks, local Room cache/FTS search and on-device romanization. Provider availability and rights remain separate from source-code licensing.
- The final CI workflows must pass on the exact branch head before this batch is considered automated-build verified. Real extraction, sound quality, OEM DSP and Android lifecycle behavior still require physical-device testing.
