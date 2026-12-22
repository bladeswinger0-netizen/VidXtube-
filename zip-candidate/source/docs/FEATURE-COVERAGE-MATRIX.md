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
| Captions | NewPipe VTT/SRT/TTML subtitle configurations exposed to Media3 native selector | Basic source integration; styling/bilingual/transcript export not implemented |
| SponsorBlock auto skip | Hash-prefix response is filtered by exact video ID; skip-action and range validation; configurable category argument; service-owned skip ticker | Core matching bug fixed and parser regression tests added; category UI, voting, submit UI and timeline markers remain unimplemented |
| DeArrow title | DeArrow title API lookup on watch page | Partial; thumbnail replacement, quality handling, retry/backoff and voting not implemented |
| Return YouTube Dislike | Dislike count lookup/display | Partial; voting and like-ratio UI not implemented |
| Related videos | NewPipe related items mapped to watch-page recommendations | Implemented in source; upstream availability varies |
| Channel uploads / subscriptions | Public RSS subscriptions and manual feed refresh | Implemented in source; WorkManager background refresh not implemented |
| Personalized home feed | Topic discovery and search; no private YouTube ranking | Not equivalent to YouTube personalized feed |
| Feed thumbnail scrubbing / chapter preview | Not reconstructed | Not implemented |
| Channel search | Search across YouTube; no channel-scoped filter yet | Not implemented |
| Casting | No casting subsystem | Not implemented |
| Comments / Niconico overlay | No comments client or overlay | Not implemented |
| Local library / playlists | Saved, history/resume, create/add/browse/play playlists | Implemented in source; full backup/restore not implemented |

## Priority for future work

1. Compile and validate the stream pipeline on the target device before adding more player features.
2. Finish SponsorBlock preferences and feedback actions; then DeArrow thumbnail pipeline and RYD voting.
3. Add custom caption settings and playback gesture controls.
4. Add channel pages, channel search and broader discovery/feed paging.
5. Evaluate casting and advanced feed/Shorts features as independent modules.
